package io.oz.sdoc;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;

import org.apache.commons.io.FileUtils;
import org.junit.jupiter.api.Test;

import io.odysz.anson.Anson;
import io.odysz.common.Configs;
import io.odysz.module.rs.AnResultset;
import io.odysz.semantic.CRUD;
import io.odysz.semantic.DATranscxt;
import io.odysz.semantic.DA.Connects;
import io.odysz.semantic.DA.DatasetCfg;
import io.odysz.semantic.jprotocol.AnsonMsg;
import io.odysz.semantic.jprotocol.AnsonMsg.MsgCode;
import io.odysz.semantic.jprotocol.AnsonResp;
import io.odysz.semantic.jserv.JRobot;
import io.odysz.semantic.meta.DocRef;
import io.odysz.semantic.meta.PeersMeta;
import io.odysz.semantic.meta.SemanticTableMeta;
import io.odysz.semantic.meta.SynChangeMeta;
import io.odysz.semantic.meta.SynDocRefMeta;
import io.odysz.semantic.meta.SynSessionMeta;
import io.odysz.semantic.meta.SynSubsMeta;
import io.odysz.semantic.meta.SynchangeBuffMeta;
import io.odysz.semantic.meta.SynodeMeta;
import io.odysz.semantic.meta.SyntityMeta;
import io.odysz.semantic.util.DAHelper;
import io.odysz.semantics.IUser;
import io.odysz.semantics.SemanticObject;
import io.oz.sdoc.docx.DocxWalker;
import io.oz.sdoc.docx.Rstree;
import io.oz.sdoc.docx.S_DocsMeta;
import io.oz.sdoc.docx.T_PhotoMeta;
import io.oz.sdoc.htmlsrv.HtmlTestPort;
import io.oz.sdoc.puck.PuckNode;
import io.oz.sdoc.puck.S_StoriesMeta;
import io.oz.sdoc.tier.DoctreeReq;
import io.oz.sdoc.tier.DoctreeResp;
import io.oz.sdoc.tier.DoctreeTier;
import io.oz.syn.DBSynTransBuilder;
import io.oz.syn.DBSyntableBuilder;
import io.oz.syn.Docheck;
import io.oz.syn.ExchangeBlock;
import io.oz.syn.ExessionAct;
import io.oz.syn.ExessionPersist;
import io.oz.syn.SynodeMode;
import io.oz.syn.SyndomContext;
import io.oz.syn.registry.Syntities;

/**
 * A doc's html package and a story's committed page are records of the album (h_photos), created as the
 * editing user's docs, the same way as a client's push, so that they are synchronized: each is logged
 * by the syn-change semantics, with the peers subscribed. Replacing one is delete &amp; insert, also from
 * another device of the user. A package before 0.8.5, a file of htmlUri, is still answered.
 * 
 * <p>Each step is exchanged with the peer R, in this process ({@link T_Synexchange}): R gets the records,
 * as doc-refs, and the replaced one deleted. Downloading a doc-ref's file is docsync.jserv's work, over
 * http, not tested here.</p>
 */
class SynPackagesTest {
	static final String webinf = "src/test/res/WEB-INF";
	static final String $vol = "$VOLUME_SYNPKG";
	static final String aconn = "synpkg.album";
	static final String synode = "Q";
	/** the peer R's album */
	static final String rconn = "synpkg.album-r";

	/** Ody's sessions on his two devices */
	static IUser ody(String device) {
		return new JRobot() {
			@Override public String uid() { return "ody"; }
			@Override public String orgId() { return "zsu"; }
			@Override public String deviceId() { return device; }
		};
	}
	static final IUser ody1 = ody("ody-phone");
	static final IUser ody2 = ody("ody-laptop");

	static String conn;
	static DoctreeTier tier;
	static T_PhotoMeta phm;
	static T_PhotoMeta rphm;

	@Test
	void testPackageRecords() throws Exception {
		File volume = new File("src/test/res/synpkg").getAbsoluteFile();
		FileUtils.deleteQuietly(volume);
		assertTrue(volume.mkdirs());
		System.setProperty($vol.substring(1), volume.getPath());
		System.setProperty($vol.substring(1) + "_R", new File(volume, "r").getPath());

		Configs.init(webinf);
		Connects.init(webinf);
		conn = Rstree.connect(webinf, volume.getPath(), synode, null, $vol);
		DatasetCfg.init(webinf);
		Rstree db = Rstree.setup(conn, true);

		phm  = album(aconn, new File(volume, "album.db"), "semantics-synpkg.xml", "syntity-synpkg.json", synode);
		rphm = album(rconn, new File(volume, "r/album.db"), "semantics-synpkg-r.xml", "syntity-synpkg-r.json", "R");
		DBSyntableBuilder qsynb = new Docheck(null, "zsu", aconn, synode, SynodeMode.peer, 16, phm, null, false).synb;
		DBSyntableBuilder rsynb = new Docheck(null, "zsu", rconn, "R", SynodeMode.peer, 16, rphm, null, false).synb;

		tier = new DoctreeTier(HtmlTestPort.doctree).conn(conn, synode)
				.importer(new DocRef().docm(phm), DocxWalker::blocks)
				.domx(qsynb.syndomx);
		tier.rstDbHlp();

		// 1. a doc built on Ody's phone: the package is his doc, logged for the peers
		S_DocsMeta docm = db.sdocm;
		DATranscxt st = new DATranscxt(conn);
		String docId = ((SemanticObject) st.insert(docm.tbl, ody1)
				.nv(docm.synode, synode)
				.nv(docm.title, "Doc tree")
				.nv(docm.creator, "ody")
				.nv(docm.state, SDocRef.State.ready)
				.ins(st.instancontxt(conn, ody1)))
				.resulve(docm.tbl, docm.pk, -1);

		File zip = db.res.htmlzip("ody", docId);
		zip.getParentFile().mkdirs();
		Files.write(zip.toPath(), new byte[] {1});
		db.built(docId, zip, "rtd-0.8", ody1);

		String synuid1 = DAHelper.getValstr(st, conn, docm, docm.htmlSynuid, docm.pk, docId);
		assertNotNull(synuid1);
		assertNull(DAHelper.getValstr(st, conn, docm, docm.htmlUri, docm.pk, docId));
		assertFalse(zip.exists()); // moved to the record's path

		AnResultset rec = record(synuid1);
		assertTrue(rec.next());
		assertEquals("ody-phone", rec.getString(phm.device));
		assertEquals(DocRes.synfolder + "/" + docId + ".zip", rec.getString(phm.fullpath));
		assertEquals(DocRes.synfolder, rec.getString(phm.folder));
		assertEquals("application/zip", rec.getString(phm.mime));
		assertEquals("ody", rec.getString(phm.shareby));
		assertTrue(rec.getString(phm.uri).startsWith($vol + "/"), rec.getString(phm.uri));
		assertEquals(1, changes(synuid1, CRUD.C));
		assertEquals(2, subscriptions(synuid1)); // the two peers

		File pkg = new File(db.doc(docId).htmlUri);
		assertTrue(pkg.getPath().startsWith(volume.getPath()), pkg.getPath());
		assertArrayEquals(new byte[] {1}, Files.readAllBytes(pkg.toPath()));

		exchange(qsynb, rsynb);
		rec = record(rconn, rphm, synuid1);
		assertTrue(rec.next(), "R hasn't got the package.");
		assertTrue(Anson.startEnvelope(rec.getString(rphm.uri)), rec.getString(rphm.uri)); // a doc-ref, its file to be downloaded
		assertEquals(DocRes.synfolder + "/" + docId + ".zip", rec.getString(rphm.fullpath));
		assertEquals("ody-phone", rec.getString(rphm.device));
		assertEquals(1, docrefs(synuid1)); // queued for downloading from Q

		// 2. built again on his laptop: the phone's record is deleted, both logged
		Files.write(zip.toPath(), new byte[] {2});
		db.built(docId, zip, "rtd-0.8", ody2);

		String synuid2 = DAHelper.getValstr(st, conn, docm, docm.htmlSynuid, docm.pk, docId);
		assertNotEquals(synuid1, synuid2);
		assertEquals(1, DAHelper.count(new DATranscxt(aconn), aconn, phm.tbl, phm.folder, DocRes.synfolder));
		assertFalse(record(synuid1).next());
		rec = record(synuid2);
		assertTrue(rec.next());
		assertEquals("ody-laptop", rec.getString(phm.device));
		assertEquals(1, changes(synuid1, CRUD.D));
		assertEquals(1, changes(synuid2, CRUD.C));
		assertArrayEquals(new byte[] {2}, Files.readAllBytes(new File(db.doc(docId).htmlUri).toPath()));

		exchange(qsynb, rsynb);
		assertFalse(record(rconn, rphm, synuid1).next(), "R still has the replaced package.");
		rec = record(rconn, rphm, synuid2);
		assertTrue(rec.next(), "R hasn't got the new package.");
		assertEquals("ody-laptop", rec.getString(rphm.device));
		assertEquals(0, docrefs(synuid1));
		assertEquals(1, docrefs(synuid2));
		assertEquals(1, DAHelper.count(new DATranscxt(rconn), rconn, rphm.tbl, rphm.folder, DocRes.synfolder));

		// 3. a story committed in Ody's session: the page is his doc too
		DoctreeReq save = new DoctreeReq("/sdoc");
		save.a(DoctreeReq.A.savePage);
		save.puckpage = (PuckNode) Anson.fromJson("{\"type\": \"io.oz.sdoc.puck.PuckNode\", \"pucktype\": \"page\", \"id\": \"root\", "
				+ "\"title\": \"Tea hills\", \"template\": \"pm-0\", \"children\": ["
				+ "{\"pucktype\": \"Text\", \"id\": \"Text-1\", \"content\": \"Three days in the tea hills\"}]}");
		String storyId = ok(tier.handle(save, ody1)).doc.docId;
		SDocRef story = ok(doctree(DoctreeReq.A.commit, storyId, ody1)).doc;

		S_StoriesMeta storym = tier.puck().stories.storym;
		String pageuid = DAHelper.getValstr(st, conn, storym, storym.htmlSynuid, storym.pk, storyId);
		rec = record(pageuid);
		assertTrue(rec.next());
		assertEquals(DocRes.synfolder + "/" + storyId + ".page.json", rec.getString(phm.fullpath));
		assertEquals("application/json", rec.getString(phm.mime));
		assertEquals(1, changes(pageuid, CRUD.C));
		assertTrue(new String(Files.readAllBytes(new File(story.htmlUri).toPath())).contains("Three days in the tea hills"));

		exchange(qsynb, rsynb);
		rec = record(rconn, rphm, pageuid);
		assertTrue(rec.next(), "R hasn't got the story's page.");
		assertEquals(DocRes.synfolder + "/" + storyId + ".page.json", rec.getString(rphm.fullpath));
		assertEquals(1, docrefs(pageuid));

		// 4. a doc built before 0.8.5: its package is the file of htmlUri, until built again
		String docId0 = ((SemanticObject) st.insert(docm.tbl, ody1)
				.nv(docm.synode, synode)
				.nv(docm.creator, "ody")
				.nv(docm.htmlUri, $vol + "/ody/doctree.html/old.zip")
				.ins(st.instancontxt(conn, ody1)))
				.resulve(docm.tbl, docm.pk, -1);
		assertEquals(new File(volume, "ody/doctree.html/old.zip"), new File(db.doc(docId0).htmlUri));

		Connects.removeSqlite(conn);
		Connects.removeSqlite(aconn);
		Connects.removeSqlite(rconn);
	}

	/**
	 * An album: h_photos in its own db, with the syn tables, the semantics and the syntity registry of a
	 * synode of domain zsu, Q, R or S.
	 * @param smtcs the semantics, of WEB-INF; h_photos' ef2.0 of the synode's volume
	 * @param syntities the syntity registry, of WEB-INF
	 * @return h_photos' meta
	 */
	static T_PhotoMeta album(String aconn, File dbfile, String smtcs, String syntities, String synid) throws Exception {
		dbfile.getParentFile().mkdirs();
		Connects.addSqlite(aconn, dbfile.getPath(), smtcs);
		DATranscxt.configRoot(webinf, new File(".").getAbsolutePath());

		T_PhotoMeta phm = new T_PhotoMeta(aconn);
		SynChangeMeta chm = new SynChangeMeta(aconn);
		SemanticTableMeta.setupSqliTables(aconn, true, new SynodeMeta(aconn), chm, new SynSubsMeta(chm, aconn),
				new SynchangeBuffMeta(chm, aconn), new SynDocRefMeta(aconn), new PeersMeta(aconn),
				new SynSessionMeta(aconn), phm);

		ArrayList<String> sqls = new ArrayList<String>();
		sqls.add("insert into syn_node (synid, org, mac, nyq, domain, oper, optime, io_oz_synuid) values "
				+ "('Q', 'zsu', '#00', 0, 'zsu', 'ody', '2026-12-29', 'Q,Q'), "
				+ "('R', 'zsu', '#01', 0, 'zsu', 'ody', '2026-12-29', 'R,R'), "
				+ "('S', 'zsu', '#02', 0, 'zsu', 'ody', '2026-12-29', 'S,S')");
		Connects.commit(aconn, DATranscxt.dummyUser(), sqls);
		Connects.clearMeta(aconn);

		// before loading the domain's context, as DBSyntableTest: the initial state of the last exchanges
		SyndomContext.incN0Stamp(aconn, new SynodeMeta(aconn), synid, "zsu");

		Syntities regists = Syntities.load(webinf, syntities, (reg) -> phm);
		for (SyntityMeta m : regists.metas.values())
			m.replace();
		DBSynTransBuilder.synSemantics(new DATranscxt(aconn), aconn, synid, regists);
		return phm;
	}

	/** the album's record of a synuid, before the first row */
	static AnResultset record(String synuid) throws Exception {
		return record(aconn, phm, synuid);
	}

	/** the record of a synuid in an album, before the first row */
	static AnResultset record(String aconn, T_PhotoMeta phm, String synuid) throws Exception {
		DATranscxt st = new DATranscxt(aconn);
		AnResultset rs = (AnResultset) st.select(phm.tbl)
				.whereEq(phm.io_oz_synuid, synuid)
				.rs(st.instancontxt(aconn, ody1))
				.rs(0);
		return rs.beforeFirst();
	}

	/** count of R's doc-refs of a record, to be downloaded (syn_docref) */
	static int docrefs(String synuid) throws Exception {
		SynDocRefMeta rfm = new SynDocRefMeta(rconn);
		return DAHelper.count(new DATranscxt(rconn), rconn, rfm.tbl, rfm.io_oz_synuid, synuid);
	}

	/** count of syn_change's logs of the record */
	static int changes(String synuid, String crud) throws Exception {
		SynChangeMeta chm = new SynChangeMeta(aconn);
		DATranscxt st = new DATranscxt(aconn);
		return ((AnResultset) st.select(chm.tbl)
				.whereEq(chm.uids, synuid)
				.whereEq(chm.crud, crud)
				.rs(st.instancontxt(aconn, ody1))
				.rs(0)).getRowCount();
	}

	/** count of the peers subscribing the record's last change */
	static int subscriptions(String synuid) throws Exception {
		SynChangeMeta chm = new SynChangeMeta(aconn);
		SynSubsMeta sbm = new SynSubsMeta(chm, aconn);
		DATranscxt st = new DATranscxt(aconn);
		return ((AnResultset) st.select(sbm.tbl, "sb")
				.j(chm.tbl, "ch", "sb.%s = ch.%s", sbm.changeId, chm.pk)
				.whereEq("ch." + chm.uids, synuid)
				.rs(st.instancontxt(aconn, ody1))
				.rs(0)).getRowCount();
	}

	static AnsonMsg<? extends AnsonResp> doctree(String a, String id, IUser usr) {
		DoctreeReq req = new DoctreeReq("/sdoc").docId(id);
		req.a(a);
		return tier.handle(req, usr);
	}

	static DoctreeResp ok(AnsonMsg<? extends AnsonResp> msg) {
		assertEquals(MsgCode.ok, msg.code(), msg.body(0).msg());
		return (DoctreeResp) msg.body(0);
	}

	/**
	 * Exchange the changes of the two synodes, both ways, the client initiating.
	 * @param srv the server's builder
	 * @param cli the client's builder
	 */
	public static void exchange(DBSyntableBuilder srv, DBSyntableBuilder cli) throws Exception {
		ExessionPersist cp = new ExessionPersist(cli, srv.syndomx.synode);
		ExchangeBlock ini = cli.initExchange(cp);

		ExessionPersist sp = new ExessionPersist(srv, cli.syndomx.synode, ini);
		ExchangeBlock rep = srv.onInit(sp, ini);

		if (rep != null) {
			cli.onInit(cp, rep);
			while (cp.hasNextChpages(cli) || rep.synact() == ExessionAct.init || rep.hasmore()) {
				ExchangeBlock req = cp.nextExchange(rep);
				rep = sp.nextExchange(req);
			}
		}

		ExchangeBlock req = cli.closexchange(cp, rep);
		assertEquals(ExessionAct.ready, cp.exstate());
		srv.onclosexchange(sp, req);
		assertEquals(ExessionAct.ready, sp.exstate());
	}
}
