package io.oz.sdoc.htmlsrv;

import static io.odysz.common.LangExt.isblank;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import io.oz.sdoc.SDocRef;

/**
 * The index.html of a published story: a shell, the same for every story but its title and cover,
 * written with j2html, for {@link ResPathsTier}, which loads the story viewer and its page:
 *
 * <pre>
 * &lt;title&gt;{title}&lt;/title&gt;
 * &lt;meta property="og:title" content="{title}"&gt; &lt;meta property="og:image" content="m/{cover}"&gt;
 * &lt;div id="story"&gt;&lt;/div&gt;
 * &lt;script src="/{pubroot}/_story/viewer.js" data-page="page.json"&gt;&lt;/script&gt;
 * </pre>
 *
 * The viewer (viewer.js, semantic-doc/src/viewer, built by the app, its css in it) renders page.json,
 * copied into /{pubroot}/_story/ by {@link ResPathsTier} when html-service starts; its media files,
 * m/&lt;synuid&gt;, are served from the story's DocRefs ({@link StoryMedia}).
 *
 * @since 0.2.2
 */
public class StoryShell {

	/** the viewer's folder under the url root of published docs, e.g. /pub/_story/: never a doc's folder */
	public static final String viewer = "_story";

	/** the story's page in its folder */
	public static final String page = "page.json";

	/**
	 * Write the story's index.html into its folder, and copy its committed page as {@link #page}.
	 *
	 * @param dir the story's folder, before it's served
	 * @param doc the story: title, cover, htmlUri (the committed page)
	 * @param pubroot url root of the published docs, e.g. "pub"
	 */
	public static void write(Path dir, SDocRef doc, String pubroot) throws IOException {
		Files.createDirectories(dir);
		Files.copy(Path.of(doc.htmlUri), dir.resolve(page));
		Files.write(dir.resolve("index.html"), shell(doc, pubroot).getBytes(StandardCharsets.UTF_8));
	}

//	static String shell(SDocRef doc, String pubroot) {
//		String v = "/" + pubroot + "/" + viewer + "/";
//		String t = isblank(doc.title) ? doc.docId : doc.title;
//		return "<!DOCTYPE html>\n" + html(
//			head(
//				meta().withCharset("utf-8"),
//				meta().withName("viewport").withContent("width=device-width, initial-scale=1"),
//				title(t),
//				meta().attr("property", "og:title").withContent(t),
//				iff(!isblank(doc.subtitle), meta().attr("property", "og:description").withContent(doc.subtitle)),
//				iff(!isblank(doc.cover), meta().attr("property", "og:image")
//						.withContent("m/" + URLEncoder.encode(doc.cover == null ? "" : doc.cover, StandardCharsets.UTF_8)))),
//			body(
//				div().withId("story"),
//				script().withSrc(v + "viewer.js").attr("data-page", page))
//		).render();
//	}
	
	static String shell(SDocRef doc, String pubroot) {
		String v = "/" + pubroot + "/" + viewer + "/";
		String t = isblank(doc.title) ? doc.docId : doc.title;

		String descMeta = isblank(doc.subtitle)
				? ""
				: "  <meta property=\"og:description\" content=\"" + escAttr(doc.subtitle) + "\">\n";

		String imgMeta = isblank(doc.cover)
				? ""
				: "  <meta property=\"og:image\" content=\"m/"
						+ URLEncoder.encode(doc.cover, StandardCharsets.UTF_8).replace("+", "%20") + "\">\n";

		return "<!DOCTYPE html>\n"
				+ "<html>\n"
				+ " <head>\n"
				+ "  <meta charset=\"utf-8\">\n"
				+ "  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n"
				+ "  <title>" + escHtml(t) + "</title>\n"
				+ "  <meta property=\"og:title\" content=\"" + escAttr(t) + "\">\n"
				+ descMeta
				+ imgMeta
				+ " </head>\n"
				+ " <body>\n"
				+ "  <div id=\"story\"></div>\n"
				+ "  <script src=\"" + escAttr(v + "viewer.js") + "\" data-page=\"" + escAttr(page) + "\"></script>\n"
				+ " </body>\n"
				+ "</html>";
	}

	private static String escHtml(String s) {
		if (s == null) return "";
		return s.replace("&", "&amp;")
				.replace("<", "&lt;")
				.replace(">", "&gt;");
	}

	private static String escAttr(String s) {
		if (s == null) return "";
		return escHtml(s).replace("\"", "&quot;");
	}
}
