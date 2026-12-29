package io.oz.sdoc.docx;

/**
 * Facts of a block-level element of a docx (a paragraph, a table, or a picture of a paragraph),
 * in document order, as a parser ({@link IDocxBlockParser}) finds them. {@link Outliner} builds the doc tree from them.
 *
 * @author ody
 */
public class DocxBlock {
	/** values of {@link DocxBlock#kind} */
	public static final String p = "p";
	public static final String table = "table";
	/** a picture, following the block of the paragraph it is in; its file: {@link #res} */
	public static final String image = "image";

	/** {@link #p}, {@link #table} or {@link #image} */
	public final String kind;
	/** path back into the source, e.g. "body/3/sdt/0" */
	public final String src;

	public String styleId;
	/** the style's display name, e.g. "heading 1" */
	public String styleName;
	public String text;
	/** numbering label as Word renders it, e.g. "1.", "a)"; null if not numbered */
	public String numLabel;

	/**
	 * Effective outline level: null for body text, 0 for heading 1, ...;
	 * -1 for the Title style (above heading 1).
	 */
	public Integer outline;

	/** image only: the picture's part (zip entry) in the docx, e.g. "word/media/image1.png" */
	public String res;

	/** table only: has merged cells (layout table) */
	public boolean hasSpans;

	/** paragraph only: the runs, text with direct formatting; empty if not collected */
	public final java.util.List<Facts> runs = new java.util.ArrayList<Facts>();

	public DocxBlock(String kind, String src) {
		this.kind = kind;
		this.src = src;
	}

	public boolean isHeading() { return outline != null; }

	public DocxBlock style(String id, String name) {
		this.styleId = id;
		this.styleName = name;
		return this;
	}

	public DocxBlock text(String t) {
		this.text = t;
		return this;
	}

	public DocxBlock outline(Integer lvl) {
		this.outline = lvl;
		return this;
	}

	public DocxBlock res(String part) {
		this.res = part;
		return this;
	}

	public DocxBlock num(String label) {
		this.numLabel = label;
		return this;
	}
}
