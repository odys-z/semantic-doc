package io.oz.sdoc.docx;

import java.util.List;

/**
 * Parses a docx into {@link DocxBlock}s, in document order.
 * The docx4j implementation is {@link io.oz.sdoc.docx.DocxWalker#blocks(String)};
 * tests can use their own.
 *
 * @author ody
 */
@FunctionalInterface
public interface IDocxBlockParser {
	List<DocxBlock> parse(String docxPath) throws Exception;
}
