package io.oz.sdoc.htmlsrv;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.eclipse.jetty.ee10.servlet.DefaultServlet;
import org.eclipse.jetty.ee10.servlet.ServletContextHandler;
import org.eclipse.jetty.ee10.servlet.ServletHolder;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.ServerConnector;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.odysz.anson.Anson;
import io.odysz.semantic.jprotocol.AnsonMsg;
import io.odysz.semantic.jprotocol.AnsonMsg.MsgCode;
import io.odysz.semantic.jprotocol.AnsonResp;
import io.odysz.semantic.jserv.WebConfig;
import io.oz.sdoc.SDocRef;
import io.oz.sdoc.tier.DoctreeResp;

/**
 * The update list's port, {@link UpdatesTier}, asked as update-portal does (by @anclient/semantier):
 * the first page, index.json written by {@link ResPathsTier}, and an older month's, asked of the synode.
 * The synode's published docs, answered to the tier's queries, are {@link #synodocs}; null: the synode
 * isn't reachable.
 */
class UpdatesTierTest {
	@TempDir
	static Path tmp;

	static Server server;
	static String root;
	static ResPathsTier tier;

	/** The docs published, as the synode keeps them. */
	static ArrayList<SDocRef> synodocs = new ArrayList<SDocRef>();

	@BeforeAll
	static void startServer() throws Exception {
		// a configured static path, as HtmlServer.multiReserver() does
		Path home = Files.createDirectories(tmp.resolve("home"));
		Files.writeString(home.resolve("index.html"), "home");

		server = new Server();
		ServerConnector connector = new ServerConnector(server);
		connector.setHost("127.0.0.1");
		connector.setPort(0);
		server.addConnector(connector);

		ServletContextHandler ctx = new ServletContextHandler(ServletContextHandler.SESSIONS);
		ctx.setContextPath("/");
		ctx.setWelcomeFiles(new String[] {"index.html"});
		ServletHolder holder = new ServletHolder("servlet0", DefaultServlet.class);
		holder.setInitParameter("resourceBase", home.toString());
		holder.setInitParameter("pathInfoOnly", "true");
		ctx.addServlet(holder, "/");
		server.setHandler(ctx);

		String tmpdir = tmp.toString().replace("\\", "/");
		WebConfig wcfg = (WebConfig) Anson.fromJson("{"
				+ "\"type\": \"io.odysz.semantic.jserv.WebConfig\", \"port\": 8901,"
				+ "\"paths\": [{\"path\": \"/*\", \"resource\": \"" + tmpdir + "/home\"}],"
				+ "\"dynaResource\": {\"handler\": \"io.oz.sdoc.htmlsrv.ResPathsTier\", \"syn_jserv\": \"http://127.0.0.1:8964/jserv-album\", \"pollInterval_snd\": 0,"
				+ "                   \"resource\": \"" + tmpdir + "/unzip\", \"danyroot\": \"pub\"}"
				+ "}");
		tier = new ResPathsTier(HtmlTestPort.respaths, HtmlTestPort.doctree, server) {
			private static final long serialVersionUID = 1L;
			@Override
			DoctreeResp queryPublishs() throws IOException {
				if (synodocs == null)
					throw new IOException("Connection refused");
				return new DoctreeResp().docs(synodocs);
			}
			@Override
			UpdateList queryUpdates(String month) throws IOException {
				if (synodocs == null)
					throw new IOException("Connection refused");
				return UpdateList.of(synodocs, month, LocalDate.now());
			}
		};
		tier.onUpdate(wcfg);
		server.start();

		root = "http://127.0.0.1:" + connector.getLocalPort();
	}

	@AfterAll
	static void stopServer() throws Exception {
		server.stop();
	}

	@Test
	void testUpdates() throws Exception {
		String today = LocalDate.now().toString();

		// published packages: one this month, one older
		SDocRef da = doc("da", "A doc 文档", "pub/a001", zip("a-1.zip", "a 1"), today + " 01:00:00");
		SDocRef db = doc("db", "Doc <b> & \"c\"", "pub/b001", zip("b-1.zip", "b 1"), "2025-01-16 02:00:00");
		synodocs = docs(da, db);
		tier.reconcile(new DoctreeResp().docs(synodocs));

		UpdateList l = updates();
		assertEquals(LocalDate.now().minusDays(UpdateList.days).toString(), l.since);
		// the port answers the same list
		assertEquals(l.writtenAt, list(MsgCode.ok, null).writtenAt);
		assertEquals(2, l.total);
		assertEquals(1, l.updates.size());
		UpdateItem a = l.updates.get(0);
		assertEquals("da", a.id);
		assertEquals("A doc 文档", a.title);
		assertEquals(UpdateItem.doc, a.category);
		assertEquals("/pub/a001/", a.url);
		assertEquals("ody", a.creator);
		assertEquals("[2025-01:1]", l.months.toString());

		// the docs themselves
		assertEquals("a 1", get("/pub/a001/").body());
		assertEquals("b 1", get("/pub/b001/index.html").body());

		// a title changed, not rebuilt: listed with the new title
		SDocRef da2 = doc("da", "A doc, renamed", "pub/a001", da.htmlUri, da.builtAt);
		synodocs = docs(da2, db);
		tier.reconcile(new DoctreeResp().docs(synodocs));
		assertEquals("A doc, renamed", updates().updates.get(0).title);

		// a001 is no longer published
		synodocs = docs(db);
		tier.reconcile(new DoctreeResp().docs(synodocs));
		l = updates();
		assertEquals(1, l.total);
		assertEquals(0, l.updates.size());
		assertEquals(404, get("/pub/a001/").statusCode());

		synodocs = docs();
		tier.reconcile(new DoctreeResp().docs(synodocs));
		l = updates();
		assertEquals(0, l.total);
		assertEquals("[]", l.months.toString());
	}

	/** An older month's list, asked of the synode. */
	@Test
	void testMonths() throws Exception {
		SDocRef db = doc("db", "Doc b", "pub/b001", zip("b-2.zip", "b 2"), "2025-01-16 02:00:00");
		SDocRef dc = doc("dc", "Doc c", "pub/c001", zip("c-2.zip", "c 2"), "2025-02-01 00:00:00");
		synodocs = docs(db, dc);

		UpdateList l = list(MsgCode.ok, "2025-01");
		assertEquals("2025-01-01", l.since);
		assertEquals(1, l.updates.size());
		assertEquals("db", l.updates.get(0).id);
		assertNull(l.months);

		list(MsgCode.exSemantic, "2025-1");

		try {
			synodocs = null;
			list(MsgCode.exIo, "2025-01");
		}
		finally {
			synodocs = docs();
		}
	}

	/** Post a request to the update list's port, as update-portal does. */
	static UpdateList list(MsgCode expect, String month) throws Exception {
		AnsonMsg<UpdatesReq> req = new AnsonMsg<UpdatesReq>(HtmlTestPort.updates)
				.body(new UpdatesReq().month(month).a(UpdatesReq.A.list));
		ByteArrayOutputStream bos = new ByteArrayOutputStream();
		req.toBlock(bos);

		String json = HttpClient.newHttpClient().send(
				HttpRequest.newBuilder(URI.create(root + "/" + HtmlTestPort.updates.url()))
					.POST(BodyPublishers.ofByteArray(bos.toByteArray())).build(),
				BodyHandlers.ofString()).body();

		@SuppressWarnings("unchecked")
		AnsonMsg<AnsonResp> resp = (AnsonMsg<AnsonResp>) Anson.fromJson(new ByteArrayInputStream(json.getBytes()));
		assertEquals(expect, resp.code(), json);
		return expect == MsgCode.ok ? ((UpdatesResp) resp.body(0)).updates : null;
	}

	/** @return update-portal's index.json, as written */
	static UpdateList updates() throws Exception {
		return (UpdateList) Anson.fromJson(Files.readString(tmp.resolve("home").resolve("update").resolve("index.json")));
	}

	static HttpResponse<String> get(String path) throws Exception {
		return HttpClient.newHttpClient().send(
				HttpRequest.newBuilder(URI.create(root + path)).GET().build(),
				BodyHandlers.ofString());
	}

	static SDocRef doc(String docId, String title, String pubpath, String htmlUri, String builtAt) {
		SDocRef d = new SDocRef(docId, title, "ody");
		d.pubpath = pubpath;
		d.htmlUri = htmlUri;
		d.builtAt = builtAt;
		return d;
	}

	static ArrayList<SDocRef> docs(SDocRef... docs) {
		return new HtmlPubReq().respubs(docs).respubs;
	}

	static String zip(String name, String indexHtml) throws Exception {
		Path z = tmp.resolve(name);
		try (OutputStream out = Files.newOutputStream(z);
			 ZipOutputStream zout = new ZipOutputStream(out)) {
			zout.putNextEntry(new ZipEntry("index.html"));
			zout.write(indexHtml.getBytes());
			zout.closeEntry();
		}
		return z.toString();
	}
}
