package io.oz.sdoc.docx;

import static io.odysz.common.LangExt.isblank;
import static io.odysz.semantic.meta.SemanticTableMeta.setupSqliTables;

import java.io.File;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;

import org.apache.commons.io.FilenameUtils;

import io.odysz.common.EnvPath;
import io.odysz.common.Utils;
import io.odysz.module.rs.AnResultset;
import io.odysz.semantic.DASemantics.SemanticHandler;
import io.odysz.semantic.DASemantics.ShFullpath2;
import io.odysz.semantic.DASemantics.smtype;
import io.odysz.semantic.DATranscxt;
import io.odysz.semantic.DA.Connects;
import io.odysz.semantic.util.DAHelper;
import io.odysz.semantic.jserv.JRobot;
import io.odysz.semantics.IUser;
import io.odysz.semantics.SemanticObject;
import io.odysz.semantics.x.SemanticException;
import io.odysz.transact.sql.parts.Logic.op;
import io.odysz.transact.sql.parts.condition.Condit;
import io.odysz.transact.sql.Update;
import io.odysz.transact.sql.parts.condition.ExprPart;
import io.odysz.transact.sql.parts.condition.Funcall;
import io.odysz.transact.x.TransException;
import io.odysz.semantic.meta.DocRef;
import io.odysz.semantic.meta.SemanticTableMeta;
import io.oz.sdoc.DocRes;
import io.oz.sdoc.DoctreeDBUpgrade;
import io.oz.sdoc.SDocRef;
import io.oz.sdoc.puck.S_StoriesMeta;
import io.oz.sdoc.puck.S_StoryNodesMeta;
import io.oz.syn.dbpicks.DbPicks;

/**
 * The doc trees model:
 * 
 * - its own db file in the synode's volume ({@link #connect(String, String, String)}, not configured in connects.xml),<br>
 * - its tables created by {@link #setup(String, boolean)} at the tier's first request.<br>
 *
 * <p>Tables, DDL by the metas, semantics in the connection's semantics xml:</p>
 * <ul>
 * <li>{@link S_DocsMeta}: headers, docId: auto key (autopk) prefixed with the synode, e.g. "X.000A";
 *     its radix and length are the synode's config.xml file-sys (radix 32) and id-len</li>
 * <li>{@link S_DocNodeMeta}: nodes of all docs, nid: auto key; fullpath; the doc root's fullpath is its nid,
 *     so a subtree, selected by fullpath prefix, never reaches into another doc</li>
 * <li>oz_autoseq, the auto keys on sqlite: created by semantic-DA's autopk handler (1.5.27)</li>
 * </ul>
 *
 * <p>A db file of an earlier version is upgraded by {@link DoctreeDBUpgrade} when connected.</p>
 *
 * <p>The docs' resources (pictures) are files beside the db file, see {@link DocRes}.</p>
 *
 * <p>Not a syntity: nothing here is synchronized.</p>
 *
 * <p>{@link #connect(String, String, String)} creates the db file, e.g. for a volume upgraded
 * from a version without doc trees.</p>
 *
 * @author ody
 */
public class Rstree {

	protected final String conn;
	public final DATranscxt st;
	protected final IUser robot;

	public final S_DocsMeta sdocm;
	public final S_DocNodeMeta nodem;
	/** the docs' resource files, beside the db file; null if not connected by {@link #connect(String, String, String)} */
	public final DocRes res;

	/** conn id: the files beside its db file, by {@link #connect(String, String, String, String, String)} */
	static final HashMap<String, DocRes> volumes = new HashMap<String, DocRes>();

	/** conn id: why its db file couldn't be upgraded, by {@link #connect(String, String, String, String)} */
	static final HashMap<String, String> upgradeErrors = new HashMap<String, String>();

	/** conn id: the picking list of its db, by {@link #connect(String, String, String, String)}, for {@link #setup(String, boolean)} */
	static final HashMap<String, DbPicks> picklists = new HashMap<String, DbPicks>();

	protected Rstree(String conn, S_DocsMeta docm, S_DocNodeMeta nodem,
			S_StoriesMeta storym, S_StoryNodesMeta snodem) throws Exception {
		this.conn = conn;
		this.res = volumes.get(conn);
		this.sdocm = docm;
		this.nodem = nodem;
		this.st = new DATranscxt(conn);
		this.robot = new JRobot();
	}

	/** semantics of the doc-tree db, in the app's WEB-INF */
	public static final String smtcs = "semantics-doctree.xml";
	/** the doc-tree db in a synode's volume, beside its doc-jserv.db */
	public static final String dbfile = "doctree.db";

	/**
	 * Connect the doc-tree db of a synode, &lt;volume&gt;/{@link #dbfile}, with the semantics
	 * {@link #smtcs}; the db file is created if there is none. Not configured in connects.xml.
	 * Call after Connects.init().
	 *
	 * <p>Without a picking list: a db file of an earlier version can't be upgraded, see
	 * {@link #connect(String, String, String, String)}.</p>
	 *
	 * @param webinf
	 * @param volume settings.json's volume, relative to webinf or absolute
	 * @param synode makes the conn id unique when several synodes share a JVM (tests)
	 * @return conn id, "doctree." + synode
	 * @throws Exception
	 */
	public static String connect(String webinf, String volume, String synode) throws Exception {
		return connect(webinf, volume, synode, null);
	}

	/**
	 * Connect the doc-tree db of a synode, &lt;volume&gt;/{@link #dbfile}, with the semantics
	 * {@link #smtcs}; the db file is created if there is none. Not configured in connects.xml.
	 * Call after Connects.init().
	 *
	 * <p>A db file of an earlier version is upgraded first ({@link DoctreeDBUpgrade}), with the picking
	 * list of the app's package. If that fails, the file is kept as it is, the synode starts, and
	 * {@link #setup(String, boolean)} answers why.</p>
	 *
	 * @param webinf
	 * @param volume settings.json's volume, relative to webinf or absolute
	 * @param synode makes the conn id unique when several synodes share a JVM (tests)
	 * @param picks the picking list, e.g. &lt;install&gt;/bin/doctree-picks.json, see {@link DbPicks}; null: none
	 * @return conn id, "doctree." + synode
	 * @throws Exception
	 * @since 0.1.4
	 */
	public static String connect(String webinf, String volume, String synode, String picks) throws Exception {
		return connect(webinf, volume, synode, picks, null);
	}

	/**
	 * Connect the doc-tree db as {@link #connect(String, String, String, String)}, with the docs' html files
	 * recorded in the volume's variable, as the ext-files of the synode (semantics.xml, ef2.0).
	 *
	 * @param volroot the volume's variable, "$" + settings.json's vol_name, e.g. "$VOLUME_HOME", already
	 * set to volume; null: the files are recorded by their absolute paths
	 * @return conn id, "doctree." + synode
	 * @since 0.1.8
	 */
	public static String connect(String webinf, String volume, String synode, String picks, String volroot) throws Exception {
		String volpath = FilenameUtils.concat(new File(webinf).getAbsolutePath(), volume);
		String dbpath = FilenameUtils.concat(volpath, dbfile);
		String conn = "doctree." + synode;

		String absinf = new File(webinf).getAbsolutePath();
		if (volroot != null && !new File(EnvPath.decodeUri(absinf, volroot)).equals(new File(volpath))) {
			Utils.warn("[Rstree] %s is %s, not the volume, %s: the docs' html files are recorded by absolute paths.",
					volroot, EnvPath.decodeUri(absinf, volroot), volpath);
			volroot = null;
		}
		DocRes res = new DocRes(absinf, volpath, volroot == null ? volpath : volroot);
		volumes.put(conn, res);

		upgradeErrors.remove(conn);
		picklists.remove(conn);
		try {
			DbPicks picklist = DbPicks.load(picks);
			if (picklist == null && picks != null)
				Utils.warn("[DoctreeDBHelper] No picking list: %s", picks);
			else if (picklist != null)
				picklists.put(conn, picklist);
			SemanticTableMeta[] metas = new SemanticTableMeta[] {
					new S_DocsMeta(), new S_DocNodeMeta(), new S_StoriesMeta(), new S_StoryNodesMeta() };
			DoctreeDBUpgrade.upgrade(conn, dbpath, smtcs, picklist, volroot, metas);
		}
		catch (Exception e) {
			e.printStackTrace();
			upgradeErrors.put(conn, String.format("Doc-tree db %s can't be upgraded: %s. "
					+ "Check the package's picking list (%s), or restore a backup of the db.",
					dbpath, e.getMessage(), picks));
		}

		Connects.addSqlite(conn, dbpath, smtcs);
		return conn;
	}

	/**
	 * Create the missing tables (DDLs are "if not exists"), the same way as a synode's
	 * Syngleton.setupSyntables(), but at any time, e.g. a volume upgraded from a version without doc trees.
	 *
	 * @param conn
	 * @param forceDrop drop the tables first (tests only): all docs are lost
	 * @return the db
	 * @throws Exception
	 */
	public static Rstree setup(String conn, boolean forceDrop) throws Exception {
		if (upgradeErrors.containsKey(conn))
			throw new SemanticException(upgradeErrors.get(conn));

		S_DocsMeta docm = new S_DocsMeta(conn);
		S_DocNodeMeta nodem = new S_DocNodeMeta(conn);
		S_StoriesMeta storym = new S_StoriesMeta(conn);
		S_StoryNodesMeta snodem = new S_StoryNodesMeta(conn);

		// oz_autoseq, for the autopks of docId and nid, is created by semantic-DA (1.5.27) when the semantics is loaded
		// the stories' tables, since 0.1.5, are created here if missing, as s_docs on a volume without doc trees
		setupSqliTables(conn, forceDrop, docm, nodem, storym, snodem);
		Connects.commit(conn, new JRobot(), nodem.ddlIndex);
		Connects.commit(conn, new JRobot(), snodem.ddlIndex);

		// loads the connection's semantics
		Rstree db = new Rstree(conn, docm, nodem, storym, snodem);
		checkSemantics(conn, docm, nodem);
		checkSemantics(conn, storym, snodem);

		// the records this version needs, e.g. the sequence of nid, if missing
		DoctreeDBUpgrade.inits(db.st, conn, picklists.get(conn));
		return db;
	}

	/**
	 * The semantics the doc tree needs, from {@link #smtcs}: a missing or stale file (e.g. a sandbox's
	 * WEB-INF copied before fullpath2) would import docs with no fullpaths, or none at all.
	 * <ul>
	 * <li>{@link S_DocsMeta}: autopk (smtype autoInc), the docIds</li>
	 * <li>{@link S_DocNodeMeta}: autopk, the nids (since 0.1.4); fullpath2 (ShFullpath2), the nodes' fullpaths
	 *     in multi-row inserts</li>
	 * </ul>
	 *
	 * @throws SemanticException what's missing, for the user: the tier answers it, the synode keeps running
	 */
	static void checkSemantics(String conn, S_DocsMeta docm, S_DocNodeMeta nodem) throws SemanticException {
		String fix = String.format("Check WEB-INF/%s (connection %s), e.g. copy it from the package's WEB-INF.", smtcs, conn);

		if (!DATranscxt.hasSemantics(conn, docm.tbl, smtype.autoInc))
			throw new SemanticException("Doc-tree semantics: no autopk for %s. %s", docm.tbl, fix);

		SemanticHandler fp = DATranscxt.getHandler(conn, nodem.tbl, smtype.fullpath2);
		if (fp == null)
			fp = DATranscxt.getHandler(conn, nodem.tbl, smtype.fullpath);
		if (!(fp instanceof ShFullpath2))
			throw new SemanticException("Doc-tree semantics: %s for %s, expecting <smtc>fullpath2</smtc>. %s",
					fp == null ? "no fullpath" : "fullpath", nodem.tbl, fix);
		if (!DATranscxt.hasSemantics(conn, nodem.tbl, smtype.autoInc))
			throw new SemanticException("Doc-tree semantics: no autopk for %s. %s", nodem.tbl, fix);
	}

	/**
	 * The semantics the stories need (since 0.1.5): autopks of {@link S_StoriesMeta} (prefixed with the
	 * synode and "S") and {@link S_StoryNodesMeta}.
	 *
	 * @throws SemanticException what's missing, for the user
	 */
	static void checkSemantics(String conn, S_StoriesMeta storym, S_StoryNodesMeta snodem) throws SemanticException {
		String fix = String.format("Check WEB-INF/%s (connection %s), e.g. copy it from the package's WEB-INF.", smtcs, conn);

		if (!DATranscxt.hasSemantics(conn, storym.tbl, smtype.autoInc))
			throw new SemanticException("Doc-tree semantics: no autopk for %s. %s", storym.tbl, fix);
		if (!DATranscxt.hasSemantics(conn, snodem.tbl, smtype.autoInc))
			throw new SemanticException("Doc-tree semantics: no autopk for %s. %s", snodem.tbl, fix);
	}

	/**
	 * Headers of all docs.
	 *
	 * @return docs
	 */
	public ArrayList<SDocRef> docs() throws TransException, SQLException {
		AnResultset rs = (AnResultset) st.select(sdocm.tbl)
				.orderby(sdocm.pk)
				.rs(st.instancontxt(conn, robot))
				.rs(0);

		ArrayList<SDocRef> docs = new ArrayList<SDocRef>();
		while (rs.next())
			docs.add(doc(rs));
		return docs;
	}

	/**
	 * Select doc record, pk = docId, from table {@link S_DocNodeMeta#tbl}
	 * @param docId
	 * @return the header, null if not found
	 */
	public SDocRef doc(String docId) throws TransException, SQLException {
		AnResultset rs = (AnResultset) st.select(sdocm.tbl)
				.whereEq(sdocm.pk, docId)
				.rs(st.instancontxt(conn, robot))
				.rs(0);
		// a story's, of kind story (since 0.1.5), if not a doc tree's
		return rs.next() ? doc(rs) : null;// stories.story(docId);
	}

	SDocRef doc(AnResultset rs) throws TransException, SQLException {
		SDocRef d = new SDocRef(rs.getString(sdocm.pk), rs.getString(sdocm.title), rs.getString(sdocm.creator));
		d.state   = rs.getString(sdocm.state);
		d.msg     = rs.getString(sdocm.msg);
		// the package's record (htmlSynuid), or a package before 0.8.5 (DB-PICKING-0.8.5 s_docs.htmlUri)
		d.htmlUri = res == null ? rs.getString(sdocm.htmlUri)
				: res.packagePath(rs.getString(sdocm.htmlSynuid, (String) null), rs.getString(sdocm.htmlUri), robot);
		d.builtAt = rs.getString(sdocm.builtAt);
		d.builtBy = rs.getString(sdocm.builtBy);
		// a db created before 0.1.3 has no such column, until upgraded
		d.template = rs.getString(sdocm.template, (String) null);
		d.pubpath = rs.getString(sdocm.pubpath);
		d.dirty   = rs.getInt(sdocm.dirty, 0) != 0;
		d.committedAt = rs.getString(sdocm.committedAt);
		return d;
	}

	/**
	 * Nodes of a doc, in tree order (fullpath), for building the forest.
	 *
	 * @param docId
	 * @return result set
	 */
	public AnResultset nodes(String docId) throws TransException, SQLException {
		return (AnResultset) st.select(nodem.tbl)
				.whereEq(nodem.docId, docId)
				.orderby(nodem.fullpath)
				.rs(st.instancontxt(conn, robot))
				.rs(0);
	}

	/**
	 * Save a node's content: tipjson, rstext, rstver; the doc gets dirty.
	 *
	 * @param n node, with nid and docId
	 * @return the doc's header
	 * @throws SemanticException the node isn't in the doc
	 */
	public SDocRef saveNode(DocxNode n, IUser usr) throws TransException, SQLException {
		SemanticObject res = (SemanticObject) st.update(nodem.tbl, usr)
				.nv(nodem.tipjson, n.tipjson)
				.nv(nodem.rstext, n.rstext)
				.nv(nodem.rstver, n.rstver)
				.whereEq(nodem.pk, n.nid)
				.whereEq(nodem.docId, n.docId)
				.post(st.update(sdocm.tbl, usr)
					.nv(sdocm.dirty, 1)
					.whereEq(sdocm.pk, n.docId))
				.u(st.instancontxt(conn, usr));
		if (res == null || res.total() == 0)
			throw new SemanticException("Can't find node %s in doc %s.", n.nid, n.docId);
		return doc(n.docId);
	}

	/** The doc gets dirty, e.g. after a tree modification. */
	public void dirty(String docId, IUser usr) throws TransException, SQLException {
		st.update(sdocm.tbl, usr)
			.nv(sdocm.dirty, 1)
			.whereEq(sdocm.pk, docId)
			.u(st.instancontxt(conn, usr));
	}

	/**
	 * The doc's work is finished: not dirty, committedAt = now.
	 * @return the doc's header
	 */
	public SDocRef commit(String docId, IUser usr) throws Exception {
		st.update(sdocm.tbl, usr)
			.nv(sdocm.dirty, 0)
			.nv(sdocm.committedAt, Funcall.now())
			.whereEq(sdocm.pk, docId)
			.u(st.instancontxt(conn, usr));
		return doc(docId);
	}

	/**
	 * The doc's html package is (re)built: htmlSynuid, or htmlUri, builtAt = now, builtBy, template.
	 * 
	 * <p>With the album configured ({@link DocRes#synpackages()}), the package is recorded there as the
	 * user's doc, synchronized, and the doc's htmlUri, a package before 0.8.5, is cleared
	 * (DB-PICKING-0.8.5 s_docs.htmlUri). Otherwise it's a file, recorded by its uri.</p>
	 * 
	 * @param zip the package, {@link DocRes#htmlzip(String, String)}; moved to its record's path
	 * @param template id of the template it was built with, see {@link SDocRef#template}
	 * @param usr the editing user
	 * @return the doc's header
	 */
	public SDocRef built(String docId, File zip, String template, IUser usr) throws Exception {
		SDocRef doc = doc(docId);
		if (doc == null)
			throw new SemanticException("No such doc: %s", docId);

		Update u = st.update(sdocm.tbl, usr)
			.nv(sdocm.builtAt, Funcall.now())
			.nv(sdocm.builtBy, usr.uid())
			.nv(sdocm.template, template)
			.whereEq(sdocm.pk, docId);

		if (res != null && res.synpackages()) {
			String old = DAHelper.getValstr(st, conn, sdocm, sdocm.htmlSynuid, sdocm.pk, docId);
			u.nv(sdocm.htmlSynuid, res.synpackage(zip, "application/zip", old, usr))
			 .nv(sdocm.htmlUri, new ExprPart());
		}
		else
			u.nv(sdocm.htmlUri, res.dburi(isblank(doc.creator) ? usr.uid() : doc.creator, zip))
			 .nv(sdocm.htmlSynuid, new ExprPart());

		u.u(st.instancontxt(conn, usr));
		return doc(docId);
	}

	/**
	 * Docs published at html-service, i. e. with a {@link SDocRef#pubpath}.
	 * The puck tree's are its own, see io.oz.sdoc.puck.PucktreeDBHelper#published().
	 * @return docs
	 */
	public ArrayList<SDocRef> published() throws TransException, SQLException {
		AnResultset rs = (AnResultset) st.select(sdocm.tbl)
				.where(new Condit(op.isNotnull, sdocm.pubpath, "null"))
				.orderby(sdocm.pk)
				.rs(st.instancontxt(conn, robot))
				.rs(0);

		ArrayList<SDocRef> docs = new ArrayList<SDocRef>();
		while (rs.next())
			docs.add(doc(rs));
		return docs;
	}

	/**
	 * The page's resources served by html-service besides its html package, see {@link SDocRef#resources}.
	 * @return null: a doc tree's html package has its resources
	 */
	public ArrayList<DocRef> resources(String docId) throws Exception {
		return null;
	}

	/**
	 * Keep the doc's context path at html-service.
	 * @param pubpath null: the doc is no longer published
	 * @return the doc's header
	 */
	public SDocRef pubpath(String docId, String pubpath, IUser usr) throws TransException, SQLException {
		st.update(sdocm.tbl, usr)
			.nv(sdocm.pubpath, pubpath)
			.whereEq(sdocm.pk, docId)
			.u(st.instancontxt(conn, usr));
		return doc(docId);
	}
}
