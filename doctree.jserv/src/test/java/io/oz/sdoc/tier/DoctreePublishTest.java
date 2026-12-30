package io.oz.sdoc.tier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.time.LocalDate;
import java.util.ArrayList;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.odysz.anson.Anson;
import io.odysz.common.Configs;
import io.odysz.semantic.DATranscxt;
import io.odysz.semantic.DA.Connects;
import io.odysz.semantic.DA.DatasetCfg;
import io.odysz.semantic.jprotocol.AnsonMsg;
import io.odysz.semantic.jprotocol.AnsonMsg.MsgCode;
import io.odysz.semantic.jprotocol.AnsonResp;
import io.odysz.semantic.jserv.JRobot;
import io.odysz.transact.sql.parts.condition.Funcall;
import io.odysz.semantics.IUser;
import io.odysz.semantics.SemanticObject;
import io.oz.sdoc.htmlsrv.UpdateList;
import io.oz.sdoc.SDocRef;
import io.oz.sdoc.docx.Rstree;
import io.oz.sdoc.docx.S_DocsMeta;
import io.oz.sdoc.htmlsrv.HtmlPubReq;
import io.oz.sdoc.htmlsrv.HtmlPubResp;
import io.oz.sdoc.htmlsrv.HtmlTestPort;
import io.oz.sdoc.puck.PuckNode;
import io.oz.sdoc.puck.ResPublisher;
import io.oz.sdoc.puck.S_StoriesMeta;

/**
 * Publishing at html-service, the synode side: c/publish, d/publish of {@link DoctreeTier}, of a
 * doc tree and a story, and html-service's query, {@link DoctreeReq.A#published}. Html-service is played by
 * {@link #htmlsrv}. Its own db: src/test/res/rpub/doctree.db.
 */
class DoctreePublishTest {
	static final String webinf = "src/test/res/WEB-INF";

	static String conn;
	static DoctreeTier tier;
	static String docId;
	static String storyId;
	static final IUser ody = new JRobot() {
		@Override public String uid() { return "ody"; }
	};

	/** What html-service was asked: "a pubpath htmlUri" */
	static final ArrayList<String> asked = new ArrayList<String>();

	/** Html-service: gives a first published doc the path "pub/x7k2p" + the count. */
	static final ResPublisher htmlsrv = new ResPublisher("http://127.0.0.1:8900", HtmlTestPort.respaths) {
		@Override
		protected HtmlPubResp post(String a, SDocRef doc) {
			asked.add(a + " " + doc.pubpath + " " + doc.htmlUri);
			if (doc.pubpath == null)
				doc.pubpath = "pub/x7k2p" + asked.size();
			return new HtmlPubResp().respubs(new HtmlPubReq().respubs(doc).respubs);
		}
	};

	@BeforeAll
	static void init() throws Exception {
		new File("src/test/res/rpub", Rstree.dbfile).delete();

		Configs.init(webinf);
		Connects.init(webinf);
		conn = Rstree.connect(webinf, "../rpub", "P");
		DatasetCfg.init(webinf);
		Rstree db = Rstree.setup(conn, true);

		tier = new DoctreeTier(HtmlTestPort.doctree)
				.conn(conn, "P")
				.publisher(htmlsrv);

		// a doc tree, built (the importer isn't needed here)
		DATranscxt st = new DATranscxt(conn);
		S_DocsMeta docm = db.sdocm;
		SemanticObject res = (SemanticObject) st.insert(docm.tbl, ody)
				.nv(docm.synode, "P")
				.nv(docm.title, "Doc tree")
				.nv(docm.creator, ody.uid())
				.nv(docm.state, SDocRef.State.ready)
				.ins(st.instancontxt(conn, ody));
		docId = res.resulve(docm.tbl, docm.pk, -1);
		// a package before 0.8.5, a file recorded by its path (htmlUri); see SynPackagesTest for records
		st.update(docm.tbl, ody)
			.nv(docm.htmlUri, "/vol/html/doc.zip")
			.nv(docm.builtAt, Funcall.now())
			.whereEq(docm.pk, docId)
			.u(st.instancontxt(conn, ody));

		// a story, saved by the editor, committed (its page file)
		DoctreeReq save = new DoctreeReq("/sdoc");
		save.a(DoctreeReq.A.savePage);
		save.puckpage = (PuckNode) Anson.fromJson("{\"type\": \"io.oz.sdoc.puck.PuckNode\", \"pucktype\": \"page\", \"id\": \"root\", "
				+ "\"title\": \"Tea hills\", \"template\": \"pm-0\", \"children\": ["
				+ "{\"pucktype\": \"Text\", \"id\": \"Text-1\", \"content\": \"Three days in the tea hills\"}]}");
		storyId = ok(tier.handle(save, ody)).doc.docId;

		S_StoriesMeta storym = tier.puck().stories.storym;
		st.update(storym.tbl, ody)
			.nv(storym.htmlUri, "/vol/html/story.page.json")
			.whereEq(storym.pk, storyId)
			.u(st.instancontxt(conn, ody));
	}

	@Test
	void testPublished() throws Exception {
		assertEquals(0, published().size());

		// the doc tree and the story published: the paths are html-service's
		SDocRef doc = ok(doctree(DoctreeReq.A.publish, docId)).doc;
		assertEquals("pub/x7k2p1", doc.pubpath);
		assertEquals("c null /vol/html/doc.zip", asked.get(0));

		SDocRef story = ok(doctree(DoctreeReq.A.publish, storyId)).doc;
		assertEquals("pub/x7k2p2", story.pubpath);
		assertEquals(SDocRef.Kind.story, story.mime);
		assertEquals("c null /vol/html/story.page.json", asked.get(1));

		// html-service's query: both trees' pages
		ArrayList<SDocRef> pubs = published();
		assertEquals(2, pubs.size());
		assertEquals(storyId, pubs.get(0).docId);
		assertEquals("pub/x7k2p2", pubs.get(0).pubpath);
		assertEquals(docId, pubs.get(1).docId);
		assertEquals("/vol/html/doc.zip", pubs.get(1).htmlUri);

		// html-service's query: the update list, of the same pages
		UpdateList l = ok(tier.handle(updates(null))).updates;
		assertEquals(2, l.total);
		assertEquals(LocalDate.now().minusDays(UpdateList.days).toString(), l.since);
		assertEquals(0, ok(tier.handle(updates("2000-01"))).updates.updates.size());
		assertEquals(MsgCode.exSemantic, tier.handle(updates("2000-1")).code());

		// the story removed
		story = ok(doctree(DoctreeReq.A.unpublish, storyId)).doc;
		assertNull(story.pubpath);
		assertTrue(asked.get(2).startsWith("d pub/x7k2p2"), asked.get(2));
		pubs = published();
		assertEquals(1, pubs.size());
		assertEquals(docId, pubs.get(0).docId);

	}

	/** A request of the editor, to the doc-tree tier. */
	static AnsonMsg<? extends AnsonResp> doctree(String a, String id) {
		DoctreeReq req = new DoctreeReq("/sdoc").docId(id);
		req.a(a);
		return tier.handle(req, ody);
	}

	static DoctreeResp ok(AnsonMsg<? extends AnsonResp> msg) {
		assertEquals(MsgCode.ok, msg.code(), msg.body(0).msg());
		return (DoctreeResp) msg.body(0);
	}

	/** html-service's query of the update list */
	static DoctreeReq updates(String month) {
		DoctreeReq req = new DoctreeReq("/sdoc").month(month);
		req.a(DoctreeReq.A.updateList);
		return req;
	}

	/** The query of html-service. */
	static ArrayList<SDocRef> published() {
		DoctreeReq req = new DoctreeReq("/sdoc");
		req.a(DoctreeReq.A.published);
		return ok(tier.handle(req)).docs;
	}
}
