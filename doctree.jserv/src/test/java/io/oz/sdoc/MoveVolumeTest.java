package io.oz.sdoc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;

import org.apache.commons.io.FileUtils;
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
import io.odysz.semantic.meta.DocRef;
import io.odysz.semantic.util.DAHelper;
import io.odysz.semantics.IUser;
import io.odysz.semantics.SemanticObject;
import io.oz.sdoc.docx.DocxWalker;
import io.oz.sdoc.docx.Rstree;
import io.oz.sdoc.docx.S_DocsMeta;
import io.oz.sdoc.docx.T_PhotoMeta;
import io.oz.sdoc.htmlsrv.HtmlPubReq;
import io.oz.sdoc.htmlsrv.HtmlPubResp;
import io.oz.sdoc.htmlsrv.HtmlTestPort;
import io.oz.sdoc.puck.PuckNode;
import io.oz.sdoc.puck.ResPublisher;
import io.oz.sdoc.puck.S_StoriesMeta;
import io.oz.sdoc.tier.DoctreeReq;
import io.oz.sdoc.tier.DoctreeResp;
import io.oz.sdoc.tier.DoctreeTier;

/**
 * The synode's volume is moved to another folder, with only its variable changed (settings.json's volume):
 * the published doc and story, and the story's media, are answered to html-service from the new folder.
 * The absolute paths recorded by versions before 0.1.8 are converted when the upgraded synode starts, then
 * the volume can be moved.
 */
class MoveVolumeTest {
	static final String webinf = "src/test/res/WEB-INF";
	static final String $vol = "$VOLUME_MOVE";

	static final IUser ody = new JRobot() {
		@Override public String uid() { return "ody"; }
	};

	/** Html-service: each doc published must have its file */
	static final ResPublisher htmlsrv = new ResPublisher("http://127.0.0.1:8900", HtmlTestPort.respaths) {
		@Override
		protected HtmlPubResp post(String a, SDocRef doc) {
			assertTrue(new File(doc.htmlUri).isFile(), doc.htmlUri);
			if (doc.pubpath == null)
				doc.pubpath = "pub/" + doc.docId.toLowerCase();
			return new HtmlPubResp().respubs(new HtmlPubReq().respubs(doc).respubs);
		}
	};

	static String conn;
	static DoctreeTier tier;

	/** A synode starts, with its volume at src/test/res/move/[folder]. */
	static void start(String folder) throws Exception {
		String volume = new File("src/test/res/move", folder).getAbsolutePath(); // as installed
		System.setProperty($vol.substring(1), volume);
		conn = Rstree.connect(webinf, volume, "M", "src/test/res/doctree-picks.json", $vol);
		tier = new DoctreeTier(HtmlTestPort.doctree).conn(conn, "M").publisher(htmlsrv);
	}

	@Test
	void moveVolume() throws Exception {
		File move = new File("src/test/res/move");
		FileUtils.deleteQuietly(move);
		File vol1 = new File(move, "vol 1"), vol2 = new File(move, "vol 2");
		assertTrue(new File(vol1, "ody/doctree.html").mkdirs());

		Configs.init(webinf);
		Connects.init(webinf);
		start("vol 1");
		DatasetCfg.init(webinf);
		Rstree db = Rstree.setup(conn, true);

		// the album, with a picture in the volume
		Files.write(new File(vol1, "tea.jpg").toPath(), new byte[] {1});
		DocRef album = album();
		DATranscxt st = new DATranscxt(conn);

		// a doc built, and a story committed
		S_DocsMeta docm = db.sdocm;
		String docId = ((SemanticObject) st.insert(docm.tbl, ody)
				.nv(docm.synode, "M")
				.nv(docm.title, "Doc tree")
				.nv(docm.creator, ody.uid())
				.nv(docm.state, SDocRef.State.ready)
				.ins(st.instancontxt(conn, ody)))
				.resulve(docm.tbl, docm.pk, -1);
		File zip = db.res.htmlzip("ody", docId);
		Files.write(zip.toPath(), new byte[] {2});
		db.built(docId, zip, "rtd-0.8", ody); // no album's records: the file, by its uri

		DoctreeReq save = new DoctreeReq("/sdoc");
		save.a(DoctreeReq.A.savePage);
		save.puckpage = (PuckNode) Anson.fromJson("{\"type\": \"io.oz.sdoc.puck.PuckNode\", \"pucktype\": \"page\", \"id\": \"root\", "
			+ "\"title\": \"Tea hills\", \"template\": \"pm-0\", \"children\": [{\"pucktype\": \"Hero\", \"id\": \"Hero-1\", \"media\": "
			+ "{\"type\": \"io.odysz.semantic.DA.DatasetCfg$AnTreeNode\", \"id\": \"00A3F1\", \"node\": {\"nodetype\": \"p\", \"mime\": \"image/jpeg\"}}}]}");
		String storyId = ok(tier.handle(save, ody)).doc.docId;
		ok(doctree(DoctreeReq.A.commit, storyId));

		S_StoriesMeta storym = tier.puck().stories.storym;
		assertEquals($vol + "/ody/doctree.html/" + docId + ".zip",
				DAHelper.getValstr(st, conn, docm, docm.htmlUri, docm.pk, docId));
		assertEquals($vol + "/ody/doctree.html/" + storyId + ".page.json",
				DAHelper.getValstr(st, conn, storym, storym.htmlUri, storym.pk, storyId));

		ok(doctree(DoctreeReq.A.publish, docId));
		ok(doctree(DoctreeReq.A.publish, storyId));
		inVolume(vol1);

		// the records before 0.1.8, absolute paths in the volume
		st.update(docm.tbl, ody)
			.nv(docm.htmlUri, zip.getAbsolutePath())
			.whereEq(docm.pk, docId)
			.u(st.instancontxt(conn, ody));
		st.update(storym.tbl, ody)
			.nv(storym.htmlUri, db.res.storypage("ody", storyId).getAbsolutePath())
			.whereEq(storym.pk, storyId)
			.u(st.instancontxt(conn, ody));
		// not in the volume: kept as it is
		String docId2 = ((SemanticObject) st.insert(docm.tbl, ody)
				.nv(docm.synode, "M")
				.nv(docm.htmlUri, "/somewhere/else/ody/doctree.html/M.zip")
				.ins(st.instancontxt(conn, ody)))
				.resulve(docm.tbl, docm.pk, -1);
		Connects.removeSqlite(conn);
		assertEquals(0, baks(vol1));

		// upgraded: converted when the synode starts, the old file backed up
		start("vol 1");
		album = album(); // only doc-tree tables are copied; the test's album stands for the synode's db
		inVolume(vol1);
		st = new DATranscxt(conn);
		assertEquals($vol + "/ody/doctree.html/" + docId + ".zip",
				DAHelper.getValstr(st, conn, docm, docm.htmlUri, docm.pk, docId));
		assertEquals($vol + "/ody/doctree.html/" + storyId + ".page.json",
				DAHelper.getValstr(st, conn, storym, storym.htmlUri, storym.pk, storyId));
		assertEquals("/somewhere/else/ody/doctree.html/M.zip",
				DAHelper.getValstr(st, conn, docm, docm.htmlUri, docm.pk, docId2));
		assertEquals(1, baks(vol1));
		Connects.removeSqlite(conn);

		// then moved; nothing to convert
		Files.move(vol1.toPath(), vol2.toPath());
		start("vol 2");
		tier.importer(album, DocxWalker::blocks);
		inVolume(vol2);
		ok(doctree(DoctreeReq.A.publish, docId));
		ok(doctree(DoctreeReq.A.publish, storyId));
		assertEquals(1, baks(vol2));
		Connects.removeSqlite(conn);
	}

	/** The album, in the doc-tree db for the test, with a picture in the volume */
	static DocRef album() throws Exception {
		DocRef album = T_PhotoMeta.album(webinf, conn, "00A3F1", "M,00A3F1", "pom.xml");
		DATranscxt st = new DATranscxt(conn);
		st.update(album.docm.tbl, ody)
			.nv(album.docm.uri, $vol + "/tea.jpg")
			.whereEq(album.docm.pk, "00A3F1")
			.u(st.instancontxt(conn, ody));
		tier.importer(album, DocxWalker::blocks);
		return album;
	}

	static int baks(File vol) {
		return vol.list((d, n) -> n.startsWith(Rstree.dbfile + ".") && n.endsWith(".bak")).length;
	}

	/** html-service's query: all the files, the doc's, the story's and its media, are in the volume */
	static void inVolume(File vol) throws Exception {
		DoctreeReq req = new DoctreeReq("/sdoc");
		req.a(DoctreeReq.A.published);
		ArrayList<SDocRef> pubs = ok(tier.handle(req)).docs;
		assertEquals(2, pubs.size());

		String root = vol.getCanonicalPath();
		for (SDocRef d : pubs) {
			File f = new File(d.htmlUri);
			assertTrue(f.isAbsolute() && f.isFile() && f.getCanonicalPath().startsWith(root), d.htmlUri);
		}
		assertEquals(1, pubs.get(0).resources.size());
		File media = new File(pubs.get(0).resources.get(0).uri64);
		assertEquals(new File(root, "tea.jpg"), media.getCanonicalFile());
	}

	static AnsonMsg<? extends AnsonResp> doctree(String a, String id) {
		DoctreeReq req = new DoctreeReq("/sdoc").docId(id);
		req.a(a);
		return tier.handle(req, ody);
	}

	static DoctreeResp ok(AnsonMsg<? extends AnsonResp> msg) {
		assertEquals(MsgCode.ok, msg.code(), msg.body(0).msg());
		return (DoctreeResp) msg.body(0);
	}
}
