package io.oz.sdoc;

import static io.odysz.common.LangExt.ifnull;
import static io.odysz.common.LangExt.isblank;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.sql.SQLException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import org.apache.commons.io.FileUtils;

import io.odysz.module.rs.AnResultset;
import io.odysz.semantic.DATranscxt;
import io.odysz.semantic.meta.DocRef;
import io.odysz.semantic.meta.ExpDocTableMeta;
import io.odysz.semantic.tier.docs.DocUtils;
import io.odysz.semantic.tier.docs.ExpSyncDoc;
import io.odysz.semantics.IUser;
import io.odysz.transact.sql.parts.ExtFilePaths;
import io.odysz.transact.sql.parts.condition.Funcall;
import io.odysz.transact.x.TransException;
import io.oz.syn.DBSynTransBuilder;
import io.oz.syn.SyndomContext;

/**
 * Resources (pictures/html-page) of the synode in the working copy
 *
 * <p>Files are recorded as the ext-files' uris (semantic.DA's ShExtFilev2), i. e. in the synode's volume,
 * e.g. $VOLUME_HOME/ody/doctree.html/X.000A.zip, composed and resolved by {@link ExtFilePaths}. The volume
 * can be moved: only its environment variable, of settings.json, changes.</p>
 *
 * <p>Since 0.1.9, a doc's html package and a story's committed page are records of the album (h_photos),
 * created as the user's docs, the same way as a client's push, so that they are synchronized, see
 * {@link #synpackage(File, String, String, IUser)}.</p>
 *
 * @author ody
 */
public class DocRes {
	/** the resources' folder of a user, in his folder of the synode's volume */
	public static final String folder = "doctree.temp";

	final File volume;

	/** the root of the uris, the volume's variable, e.g. "$VOLUME_HOME", as args[0] of ShExtFilev2 */
	final String volroot;
	/** absolute path, what a relative volume is relative to */
	final String webinf;

	/**
	 * @param webinf absolute path of WEB-INF
	 * @param volume the folder of the doc-tree db
	 * @param volroot the volume's variable, e.g. "$VOLUME_HOME", or the folder if there isn't one
	 */
	public DocRes(String webinf, String volume, String volroot) {
		this.webinf  = webinf;
		this.volume  = new File(volume);
		this.volroot = volroot;
	}

	/**
	 * The folder of the packages' records in the album, also the prefix of their client paths:
	 * io.oz.semantic-doc.html/&lt;docId&gt;.zip, io.oz.semantic-doc.html/&lt;storyId&gt;.page.json.
	 * @since 0.1.9
	 */
	public static final String synfolder = "io.oz.semantic-doc.html";

	/** the album, h_photos, where the packages are recorded */
	DocRef docref;
	/** the synode's domain, for the packages' records to be synchronized */
	SyndomContext domx;

	/**
	 * Record the packages in the album, synchronized.
	 * Without one of them, the packages are files of {@link #htmlfolder}, recorded by their uris
	 * (htmlUri), e.g. the demo server, without a synode.
	 * 
	 * @param album the album's doc table, e.g. h_photos'
	 * @param domx the synode's domain
	 * @return this
	 * @since 0.1.9
	 */
	public DocRes packages(DocRef album, SyndomContext domx) {
		this.docref = album;
		this.domx  = domx;
		return this;
	}

	/** @return true if the packages are recorded in the album, see {@link #packages(DocRef, SyndomContext)} */
	public boolean synpackages() {
		return docref != null && docref.docm != null && domx != null;
	}

	/**
	 * Record a package as the user's doc in the h_photos, the same way as a client's push (ExpDoctier's
	 * block chain), so that it is synchronized: the syn-change semantics is triggered, as by ef2.0.
	 * 
	 * <p>The record of the earlier package, if any, is deleted first, also synchronized: replacing a package
	 * is delete &amp; insert. So is a record of the same client path, e.g. left by a failed build.</p>
	 * 
	 * @param file the built package, in {@link #htmlfolder}, moved to the record's path
	 * @param mime e.g. "application/zip"
	 * @param old the earlier package's io_oz_synuid, htmlSynuid; null: none
	 * @param usr the editing user, of an org; his device, or this synode's id if the session has none,
	 * is the record's device
	 * @return the record's io_oz_synuid, the new htmlSynuid
	 * @since 0.1.9
	 */
	public String synpackage(File file, String mime, String old, IUser usr) throws Exception {
		ExpDocTableMeta m = docref.docm;
		String conn = m.conn();
		DBSynTransBuilder b = new DBSynTransBuilder(domx);

		String device = ifnull(usr.deviceId(), domx.synode);
		String clientpath = synfolder + "/" + file.getName();

		if (!isblank(old))
			DocUtils.delSynfile(b, conn, old, usr, m);
		b.delete(m.tbl, usr)
			.whereEq(m.device, device)
			.whereEq(m.fullpath, clientpath)
			.d(b.instancontxt(conn, usr));

		ExpSyncDoc doc = new ExpSyncDoc()
				.clientname(file.getName())
				.clientpath(clientpath)
				.folder(synfolder)
				.device(device)
				.mime(mime)
				.size(file.length()); // org: the user's, see DocUtils.createFileBy64()

		String pid = DocUtils.createSynfile(b, conn, doc, file.getAbsolutePath(), usr, m);
		return synuid(b, conn, pid, usr);
	}

	/** @return the record's io_oz_synuid */
	String synuid(DATranscxt b, String conn, String pid, IUser usr) throws TransException, SQLException {
		ExpDocTableMeta m = docref.docm;
		AnResultset rs = (AnResultset) b.select(m.tbl)
				.col(m.io_oz_synuid)
				.whereEq(m.pk, pid)
				.rs(b.instancontxt(conn, usr))
				.rs(0);
		return rs.next() ? rs.getString(m.io_oz_synuid) : null;
	}

	/**
	 * A package's file on this synode.
	 * 
	 * @param synuid htmlSynuid, the package's record
	 * @param dburi htmlUri, a package before 0.8.5, read only if synuid is blank
	 * (DB-PICKING-0.8.5 s_docs.htmlUri, DB-PICKING-0.8.5 s_stories.htmlUri)
	 * @return the absolute path; null if the record isn't here, or not synchronized yet (its uri is a doc-ref),
	 * or the album isn't configured
	 * @since 0.1.9
	 */
	public String packagePath(String synuid, String dburi, IUser usr) throws TransException, SQLException {
		if (isblank(synuid))
			return resolve(dburi);
		if (docref == null || docref.docm == null)
			return null;

		ExpDocTableMeta m = docref.docm;
		DATranscxt st = new DATranscxt(m.conn());
		AnResultset rs = (AnResultset) st.select(m.tbl)
				.col(m.uri)
				.col(Funcall.isEnvelope(m.uri), ExpDocTableMeta.isDocRef)
				.whereEq(m.io_oz_synuid, synuid)
				.rs(st.instancontxt(m.conn(), usr))
				.rs(0);
		if (!rs.next() || rs.getInt(ExpDocTableMeta.isDocRef, 0) != 0)
			return null;
		String path = ExtFilePaths.decodeUriPath(rs.getString(m.uri));
		return isblank(path) ? null : path;
	}

	/**
	 * The uri to be recorded (htmlUri) of a file in {@link #htmlfolder}.
	 *
	 * <p>ISSUE overhaul-transact-da #1, #5 (semantic-jserv/issues/overhaul-transact-da.md): only the uri is
	 * composed here, the file is still written by java.io / nio at the path of {@link #htmlzip(String, String)},
	 * until semantic.transact provides a virtual file system. The uris recorded are already of its form.</p>
	 *
	 * @param uid the doc's creator
	 * @param html {@link #htmlzip(String, String)} or {@link #storypage(String, String)}
	 * @return e.g. $VOLUME_HOME/ody/doctree.html/X.000A.zip
	 * @since 0.1.8
	 */
	public String dburi(String uid, File html) {
		return new ExtFilePaths(volroot, html.getName(), null)
				.prefix(uid + "/" + htmlfolder)
				.dburi(true);
	}

	/**
	 * Resolve a recorded htmlUri, in the volume where it is now. Absolute paths recorded before 0.1.8 are
	 * converted when the db is connected, by {@link DoctreeDBUpgrade}.
	 *
	 * @param dburi see {@link #dburi(String, File)}
	 * @return the absolute path; null or blank as it is
	 * @since 0.1.8
	 */
	public String resolve(String dburi) {
		return isblank(dburi) ? dburi : ExtFilePaths.decodeUri(webinf, dburi);
	}

	/**
	 * The doc's folder, may not exist yet.
	 *
	 * @param uid the doc's creator
	 * @param docId
	 * @throws IOException uid or docId isn't a folder name
	 */
	public File dir(String uid, String docId) throws IOException {
		return new File(new File(new File(volume, name(uid)), folder), name(docId));
	}

	/**
	 * @param uid the doc's creator
	 * @param docId
	 * @param resId a file name, no path
	 * @return the resource's file, may not exist
	 * @throws IOException resId isn't a file name
	 */
	public File file(String uid, String docId, String resId) throws IOException {
		return new File(dir(uid, docId), name(resId));
	}

	/** the folder of html builds of a user, in his folder of the synode's volume */
	public static final String buildfolder = "doctree.build";
	/** the folder of built html packages (zip) of a user, in his folder of the synode's volume */
	public static final String htmlfolder = "doctree.html";

	/**
	 * The doc's build folder (Sphinx source, doctrees and html), may not exist yet.
	 * 
	 * @param uid the doc's creator
	 * @param docId
	 */
	public File builddir(String uid, String docId) throws IOException {
		return new File(new File(new File(volume, name(uid)), buildfolder), name(docId));
	}

	/**
	 * The doc's html package, &lt;volume&gt;/&lt;uid&gt;/{@link #htmlfolder}/&lt;docId&gt;.zip, may not exist.
	 * 
	 * @param uid the doc's creator
	 * @param docId
	 */
	public File htmlzip(String uid, String docId) throws IOException {
		return new File(new File(new File(volume, name(uid)), htmlfolder), name(docId) + ".zip");
	}

	/**
	 * A story's committed page, &lt;volume&gt;/&lt;uid&gt;/{@link #htmlfolder}/&lt;storyId&gt;.page.json,
	 * beside the doc trees' html packages; may not exist.
	 *
	 * @param uid the story's creator
	 * @param storyId
	 * @since 0.1.5
	 */
	public File storypage(String uid, String storyId) throws IOException {
		return new File(new File(new File(volume, name(uid)), htmlfolder), name(storyId) + ".page.json");
	}

	/** a file / folder name, no path */
	static String name(String n) throws IOException {
		if (isblank(n) || !n.equals(new File(n).getName()) || n.startsWith("."))
			throw new IOException("Not a name of a resource, doc or user: " + n);
		return n;
	}

	/**
	 * Copy a part of a docx, e.g. a picture, into the doc's folder; a file of the name is replaced.
	 *
	 * @param uid the doc's creator
	 * @param docId
	 * @param docx path of the docx
	 * @param part zip entry in the docx, e.g. "word/media/image1.png"
	 * @return resId, the file's name: "image1.png"
	 * @throws IOException no such part, or the file can't be written
	 */
	public String saveDocxPart(String uid, String docId, String docx, String part) throws IOException {
		String resId = part.substring(part.lastIndexOf('/') + 1);
		File f = file(uid, docId, resId);

		try (ZipFile zip = new ZipFile(docx)) {
			ZipEntry e = zip.getEntry(part);
			if (e == null)
				throw new IOException(String.format("No part %s in %s.", part, docx));
			Files.createDirectories(f.getParentFile().toPath());
			try (InputStream in = zip.getInputStream(e)) {
				Files.copy(in, f.toPath(), StandardCopyOption.REPLACE_EXISTING);
			}
		}
		return resId;
	}

	/** Delete the doc's folder with its resources, e.g. of a failed import. */
	public void delete(String uid, String docId) {
		try { FileUtils.deleteQuietly(dir(uid, docId)); }
		catch (IOException e) { } // not a folder: nothing to delete
	}
}
