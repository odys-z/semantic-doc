package io.oz.sdoc.puck;

import java.util.ArrayList;

import io.odysz.anson.Anson;
import io.odysz.anson.AnsonField;
import io.odysz.semantic.DA.DatasetCfg.AnTreeNode;

/**
 * A story's page, and each block of it: semantic-doc's TS PuckNode (storytree/templates.ts),
 * {pucktype, id, ...props, children}, "pucktype", not "type", which Anson reads as the class.
 * The TS PuckNode is an Anson too, so the client's blocks carry "type"; blocks without it are
 * typed by the fields (children's valType).
 *
 * <p>Media are the album tree's nodes as dropped, AnTreeNode: id the h_photos pid while editing;
 * node.synuid, the record's io_oz_synuid, set when the story is committed.</p>
 *
 * @since 0.1.5
 */
public class PuckNode extends Anson {
	/** Values of {@link PuckNode#pucktype}. */
	public static class Type {
		public static final String page = "page";
		public static final String hero = "Hero";
		public static final String text = "Text";
		public static final String gallery = "Gallery";
		public static final String heroCarousel = "HeroCarousel";
		public static final String splitFeature = "SplitFeature";
		public static final String spacer = "Spacer";
	}

	/** see {@link Type} */
	public String pucktype;
	/** Puck's id: "root" of the page, e.g. "Hero-1" of a block */
	public String id;

	/** page: the template started from, e.g. "pm-0" */
	public String template;
	/** page, Hero */
	public String title;
	/** page, Hero */
	public String subtitle;
	/** Text */
	public String content;
	/** Gallery */
	public String layout;

	/**
	 * page: the album media referenced by the blocks, json of a map, h_photos pid → Puck block ids,
	 * s_stories.refs ({@link S_StoriesMeta#refs}); maintained by the editor, passed through here.
	 */
	public String refs;

	/**
	 * Json of the node's other props, kept as they are, e.g. {"bg": "#202020", "side": "right"}:
	 * s_stories.style of the page, s_storynodes.style of a block; packed and unpacked by the editor
	 * (story-config.tsx, fromPuck() / toPuck()).
	 */
	public String style;

	/** Hero: the album node dropped (a media) */
	public AnTreeNode media;

	/** Gallery: the album nodes dropped, a folder's children */
	@AnsonField(valType="io.odysz.semantic.DA.DatasetCfg$AnTreeNode")
	public ArrayList<AnTreeNode> items;

	/** page: the blocks */
	@AnsonField(valType="io.oz.sdoc.puck.PuckNode")
	public ArrayList<PuckNode> children;

	public PuckNode() { }

	public PuckNode(String pucktype, String id) {
		this.pucktype = pucktype;
		this.id = id;
	}
}
