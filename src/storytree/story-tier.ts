import { AnTreeNode } from '@anclient/semantier';

/** the nodes with their src, for GalleryView / Lightbox (which use node.src if set) */
export const withSrc = (items: AnTreeNode[] | undefined, src: (n: AnTreeNode) => string) =>
	(items ?? []).map((n) => ({ ...n, node: { ...n.node, src: src(n) } }) as AnTreeNode);