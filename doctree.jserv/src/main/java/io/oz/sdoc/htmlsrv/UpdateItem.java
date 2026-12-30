package io.oz.sdoc.htmlsrv;

import static io.odysz.common.LangExt.isblank;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

import io.odysz.anson.Anson;
import io.oz.sdoc.SDocRef;

/**
 * A published page in the {@link UpdateList}, the same as update-portal's ResourceItem
 * (semantic-doc/update-portal/src/resource-directory.ts).
 *
 * @since 0.1.8
 */
public class UpdateItem extends Anson {
	/** {@link #category} of a doc tree's page */
	public static final String doc = "doc";
	/** {@link #category} of a story's page */
	public static final String story = "story";

	/** the doc's id */
	public String id;
	/** {@link #doc} or {@link #story} */
	public String category;
	public String title;
	/** the subtitle */
	public String summary;
	public String creator;
	/** the page, /{pubpath}/, e.g. /pub/er3cou/ */
	public String url;
	/** a story's cover, /{pubpath}/m/{synuid}; null for doc trees */
	public String image;
	public ArrayList<String> tags;
	/** {@link #updatedAt(SDocRef)} */
	public String updatedAt;

	public UpdateItem() { }

	/**
	 * @param d a published page, with pubpath
	 */
	public UpdateItem(SDocRef d) {
		id        = d.docId;
		category  = SDocRef.Kind.story.equals(d.mime) ? story : doc;
		title     = isblank(d.title) ? d.pubpath : d.title;
		summary   = d.subtitle;
		creator   = d.creator;
		url       = "/" + d.pubpath + "/";
		image     = isblank(d.cover) ? null
				  : url + "m/" + URLEncoder.encode(d.cover, StandardCharsets.UTF_8).replace("+", "%20");
		tags      = new ArrayList<String>();
		updatedAt = updatedAt(d);
	}

	/**
	 * @return when the page was last changed: built (a doc tree's html, a story's page), else committed;
	 * "" if neither is known. When it was published isn't recorded.
	 */
	public static String updatedAt(SDocRef d) {
		return !isblank(d.builtAt) ? d.builtAt : isblank(d.committedAt) ? "" : d.committedAt;
	}
}
