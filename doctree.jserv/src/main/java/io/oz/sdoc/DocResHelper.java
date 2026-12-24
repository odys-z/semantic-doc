package io.oz.sdoc;

import static io.odysz.common.LangExt.isblank;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import org.apache.commons.io.FileUtils;

import io.odysz.common.EnvPath;
import io.odysz.transact.sql.parts.ExtFilePaths;

/**
 * Resources (pictures/html-page) of the synode in the working copy
 *
 * <p>Files are recorded as the ext-files' uris (semantic.DA's ShExtFilev2), i. e. in the synode's volume,
 * e.g. $VOLUME_HOME/ody/doctree.html/X.000A.zip, composed and resolved by {@link ExtFilePaths}. The volume
 * can be moved: only its environment variable, of settings.json, changes.</p>
 *
 * @author ody
 */
public class DocResHelper {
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
	public DocResHelper(String webinf, String volume, String volroot) {
		this.webinf  = webinf;
		this.volume  = new File(volume);
		this.volroot = volroot;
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
