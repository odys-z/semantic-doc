package io.oz.sdoc.docx;

import static io.odysz.common.LangExt.ifnull;
import static io.odysz.common.LangExt.isblank;
import static io.odysz.common.LangExt.mustnonull;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import io.odysz.common.Utils;
import io.odysz.semantic.DATranscxt;
import io.odysz.semantic.jserv.JRobot;
import io.odysz.semantic.meta.DocRef;
import io.odysz.semantic.meta.ExpDocTableMeta;
import io.odysz.semantic.tier.docs.DocUtils;
import io.odysz.semantics.IUser;
import io.odysz.semantics.SemanticObject;
import io.odysz.semantics.x.SemanticException;
import io.oz.sdoc.SDocRef;
import io.oz.sdoc.docx.Outliner.Outline;

/**
 * Imports a docx into the working copy, in the background:
 *
 * <pre>
 * start():  resolve the docx, a record of the doc table (h_photos) → insert the header (state parsing) → answer it
 * worker:   parse → outline, inserting the nodes section by section and saving the pictures as
 *           the doc's resource files ({@link Outliner}) → header ready
 *           | nodes and resources deleted, header failed + msg (not a transaction)
 * </pre>
 *
 * One worker thread: imports run one by one.
 *
 * @author ody
 */
public class DocxImporter {

	final Rstree db;
	final String conn;
	/** the doc table of the docx files, {@link DocRef#docm}, e.g. h_photos' meta */
	final DocRef source;
	final IDocxBlockParser parser;
	final ExecutorService worker;
	final IUser robot;

	/** last submitted import, for tests */
	Future<?> last;

	/**
	 * @param conn the doc-tree db
	 * @param db the working copy
	 * @param source the doc table of the docx files, {@link DocRef#docm}, e.g. h_photos' meta
	 * @param parser e.g. {@link DocxWalker#blocks(String)}
	 */
	public DocxImporter(String conn, Rstree db, DocRef source, IDocxBlockParser parser) {
		this.conn = conn;
		this.db = db;
		this.source = mustnonull(source, "The docx source, the doc table's DocRef, is required by the importer.");
		mustnonull(source.docm, "The docx source's doc table meta (DocRef.docm) is required by the importer.");
		this.parser = parser;
		this.robot = new JRobot();
		this.worker = Executors.newSingleThreadExecutor((r) -> {
			Thread t = new Thread(r, "sdoc-import");
			t.setDaemon(true);
			return t;
		});
	}

	/**
	 * Create the doc header and start parsing.
	 *
	 * @param synode for the doc id
	 * @param originRefId the docx's record, its io_oz_synuid in the doc table
	 * @param title null: the docx's Title, else its file name
	 * @param creator the session's user, the owner of the doc's resource folder; blank: the robot
	 * @return the header, state {@link SDocRef.State#parsing}
	 * @throws Exception the docx can't be found (nothing created)
	 */
	public SDocRef start(String synode, String originRefId, String title, String creator) throws Exception {
		String path = path(originRefId);
		if (isblank(path) || !Path.of(path).toFile().isFile())
			throw new IllegalArgumentException(String.format("Docx not found: %s, %s", originRefId, path));

		String uid = isblank(creator) ? robot.uid() : creator;

		DATranscxt st = new DATranscxt(conn);
		S_DocsMeta docm = db.sdocm;
		SemanticObject res = (SemanticObject) st.insert(docm.tbl, robot)
			.nv(docm.synode, synode) // docId: autopk, prefixed with the synode
			.nv(docm.title, title)
			.nv(docm.creator, uid)
			.nv(docm.state, SDocRef.State.parsing)
			.nv(docm.refId, originRefId)
			.ins(st.instancontxt(conn, robot));
		String docId = res.resulve(docm.tbl, docm.pk, -1);

		String filename = Path.of(path).getFileName().toString();
		last = worker.submit(() -> run(docId, path, title, filename, uid));

		return db.doc(docId);
	}

	/**
	 * The docx's file: the record's uri in the doc table, an ext-file path (semantic.DA's ShExtFilev2).
	 * @param synuid the record's io_oz_synuid
	 * @return absolute path, null if there's no such record
	 */
	String path(String synuid) throws Exception {
		ExpDocTableMeta m = source.docm;
		try {
			return DocUtils.resolvExtpath_byuid(new DATranscxt(m.conn()), m.conn(), synuid, robot, m);
		} catch (SemanticException e) {
			return null;
		}
	}

	/** Wait for the last submitted import, for tests. */
	public void await() throws Exception {
		if (last != null) last.get();
	}

	void run(String docId, String path, String title, String filename, String uid) {
		try {
			S_DocsMeta docm = db.sdocm;
			S_DocNodeMeta nodem = db.nodem;
			DATranscxt st = new DATranscxt(conn);

			List<DocxBlock> blocks = parser.parse(path);

			// the nodes are inserted by the outliner, section by section
			Outline o = new Outliner(conn, nodem, robot)
					.resources(db.res, uid, path) // the pictures: files of the doc's resource folder
					.outline(docId, blocks, title, filename);

			st.update(docm.tbl, robot)
				.nv(docm.title, o.title)
				.nv(docm.state, SDocRef.State.ready)
				.whereEq(docm.pk, docId)
				.u(st.instancontxt(conn, robot));
		} catch (Throwable e) {
			Utils.warnT(new Object() {}, "Importing %s failed: %s", path, e.getMessage());
			e.printStackTrace();
			try {
				DATranscxt st = new DATranscxt(conn);
				// not a transaction: drop the sections already inserted, and the pictures saved
				if (db.res != null)
					db.res.delete(uid, docId);
				st.delete(db.nodem.tbl, robot)
					.whereEq(db.nodem.docId, docId)
					.d(st.instancontxt(conn, robot));
				st.update(db.sdocm.tbl, robot)
					.nv(db.sdocm.state, SDocRef.State.failed)
					.nv(db.sdocm.msg, ifnull(e.getMessage(), e.getClass().getName()))
					.whereEq(db.sdocm.pk, docId)
					.u(st.instancontxt(conn, robot));
			} catch (Exception x) {
				x.printStackTrace();
			}
		}
	}
}
