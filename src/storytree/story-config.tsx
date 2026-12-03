/**
 * The Puck config of stories, the same for the editor (Puck) and the published page (Render).
 *
 * A story's page is a tree of PuckNode, io.oz.sdoc.puck.PuckNode (templates.ts), {pucktype, id,
 * ...props, children}: "pucktype", not "type", which is Anson's. Puck takes its own Data,
 * {root: {props}, content: [{type, props}]}: toPuck() / fromPuck() at the boundary.
 *
 * Media are the album tree's AnTreeNodes, as dropped: a Hero's media, a Gallery's items. A
 * Gallery shows its items with anreact's GalleryView, opening Lightbox with them; their src is
 * Puck's metadata.mediaSrc(node), set as node.src:
 * - editor: a session link, GalleryView.imgSrcReq(node.id, ...), node.id the h_photos pid;
 * - published: html-service's m/<node.synuid>, synuid set by the synode when committing.
 */
import React from 'react';
import type { ComponentConfig, Config, Data } from '@puckeditor/core';
import type { AnTreeNode } from '@anclient/semantier';
import { GalleryView, Lightbox, regex } from '@anclient/anreact';

import { PuckNode } from './templates';
import { MediaDrop } from './dedia-drop';
import './story.css';
import { HeroCarousel } from './hero-carousel';
import { SplitFeature } from './split-feature';
import { withSrc } from './story-tier';
import { type StoryBlockProps, blockFields, blockStyle, colorField } from './story-block';

/** Puck's metadata of the editor: media as session links; drops applied by the editor */
export function editorMetadata(mediaSrc: (n: AnTreeNode) => string,
		onDrop: (id: string, dropped: AnTreeNode[]) => void) {
	return { mediaSrc, onDrop };
}

/** Puck's metadata of a published story: media by html-service's map, relative to the story */
export function viewerMetadata() {
	return {
		mediaSrc: (n: AnTreeNode) => `m/${encodeURIComponent(String(n.node?.synuid ?? ''))}`,
		onDrop: undefined as ((id: string, dropped: AnTreeNode[]) => void) | undefined,
	};
}

// /** the nodes with their src, for GalleryView / Lightbox (which use node.src if set) */
// const withSrc = (items: AnTreeNode[] | undefined, src: (n: AnTreeNode) => string) =>
// 	(items ?? []).map((n) => ({ ...n, node: { ...n.node, src: src(n) } }) as AnTreeNode);

/**
 * Text edited in place: Puck's contentEditable fields, also in the fields panel. In the editor, the
 * props are Puck's inline editors (ReactNodes, saved as strings); in a published page, the strings.
 * Elements with sdoc-story-editable keep a place to click into while empty (story.css).
 */
const Hero: ComponentConfig<StoryBlockProps & { title?: string, subtitle?: string, media?: AnTreeNode }> = {
	fields: {
		...blockFields,
		title:    { type: 'text', label: 'title', contentEditable: true },
		subtitle: { type: 'text', label: 'subtitle', contentEditable: true },
	},
	render: ({ id, bg, title, subtitle, media, puck }) => {
	  /** the cover, the media dropped, with its src (Puck's metadata) */
	  const cover = media && withSrc([media as AnTreeNode], puck.metadata.mediaSrc)[0];
	  return (
		<MediaDrop onDrop={(dropped) => puck.metadata.onDrop?.(id, dropped)}>
			{/* with a cover, a banner: the title and subtitle over its lower part (story.css) */}
			<div className={cover ? 'sdoc-story-hero sdoc-story-hero-banner' : 'sdoc-story-hero'}
				style={blockStyle({ bg })}>
				{cover && (regex.mime2type(String(cover.node?.mime ?? '')) === 'video'
					? <video className='sdoc-story-cover' src={String(cover.node.src)} controls />
					: <img className='sdoc-story-cover' src={String(cover.node.src)}
						alt={String(cover.node?.docname ?? cover.id)} />)}
				<div className='sdoc-story-hero-text'>
					<h1 className='sdoc-story-editable'>{title}</h1>
					{(puck.isEditing || subtitle) && <p className='sdoc-story-editable'>{subtitle}</p>}
				</div>
			</div>
		</MediaDrop>);
	},
};

const Text: ComponentConfig<StoryBlockProps & { content?: string }> = {
	fields: {
		...blockFields,
		content: { type: 'textarea', label: 'text', contentEditable: true },
	},
	render: ({ bg, content }) =>
		<div className='sdoc-story-text sdoc-story-editable' style={blockStyle({ bg })}>{content}</div>,
};

const Gallery: ComponentConfig<StoryBlockProps & { items?: AnTreeNode[], layout?: string }> = {
	fields: { ...blockFields },
	render: ({ id, bg, items, puck }) => {
		const photos = withSrc(items as AnTreeNode[] | undefined, puck.metadata.mediaSrc);
		return (
			<MediaDrop onDrop={(dropped) => puck.metadata.onDrop?.(id, dropped)}>
				<div className='sdoc-story-gallery' style={blockStyle({ bg })}>
					{photos.length
					  ? // anreact's gallery, the photos with their src (node.src); remounted when they change,
						// as GalleryView takes its photos once, when mounted
						<GalleryView key={photos.map((n) => n.id).join(',')} visible uri='' cid={id} docuri=''
							photos={photos}
							lightbox={(ps, opts) => <Lightbox {...opts} open={!!opts?.open} showResourceCount photos={ps} />} />
					  : puck.isEditing && <div className='sdoc-story-hint'>Drop a folder or media here</div>}
				</div>
			</MediaDrop>);
	},
};

/**
 * A transparent blank between blocks, its height set in the fields panel. Shown, dashed, only while
 * editing; no background of its own, so the page's shows through.
 */
const Spacer: ComponentConfig<{ height?: number }> = {
	defaultProps: { height: 48 },
	fields: {
		height: { type: 'number', label: 'height (px)', min: 0, step: 8 },
	},
	render: ({ height, puck }) =>
		<div className={puck.isEditing ? 'sdoc-story-spacer sdoc-story-spacer-editing' : 'sdoc-story-spacer'}
			style={{ height: height ?? 48 }}>
			{puck.isEditing && <span>{height ?? 48} px</span>}
		</div>,
};

/**
 * The page: its title and colors, the root's props (a PuckNode page's fields). The colors are css
 * variables, --story-bg and --story-fg, under all blocks: a block's own bg, else the page's.
 */
type StoryPageProps = { title?: string, bg?: string, fg?: string };

export const storyConfig: Config = {
	root: {
		fields: {
			title: { type: 'text', label: 'title' },
			bg:    colorField('page background'),
			fg:    colorField('text color'),
		},
		render: ({ children, bg, fg }: StoryPageProps & { children?: React.ReactNode }) =>
			<div className='sdoc-story-page'
				style={{ '--story-bg': bg, '--story-fg': fg, background: bg, color: fg } as React.CSSProperties}>
				{children}
			</div>,
	},
	components: { Hero, Text, Gallery, HeroCarousel, SplitFeature, Spacer } as Config['components'],
};

/**
 * The props kept as json in a node's style, PuckNode.style (s_stories.style of the page,
 * s_storynodes.style of a block), not in columns of their own: a new one needs no db change.
 * A template may give them as fields of its nodes too, e.g. "bg": "#101010".
 */
export const styleKeys = ['bg', 'fg', 'side', 'height', 'autoPlay', 'interval'] as const;

/** a node's fields as Puck's props: its style unpacked, Anson's "type" and "pucktype" taken off */
function unpackStyle(n: PuckNode): Record<string, any> {
	const { pucktype: _p, type: _t, children: _c, style, ...props } = n as PuckNode & Record<string, any>;
	let packed = {};
	try { packed = style ? JSON.parse(style) : {}; }
	catch (e) { console.warn(`Story node ${n.id}: style ignored, not json.`, style); }
	return { ...props, ...packed };
}

/** Puck's props as a node's fields: the {@link styleKeys} packed into style */
function packStyle(props: Record<string, any>): Record<string, any> {
	const rest = { ...props };
	const style: Record<string, any> = {};
	for (const k of styleKeys) {
		if (rest[k] !== undefined && rest[k] !== null) style[k] = rest[k];
		delete rest[k];
	}
	return { ...rest, style: Object.keys(style).length ? JSON.stringify(style) : undefined };
}

/**
 * A story's page as Puck's Data: the root's fields as root props, its children as content,
 * their styles unpacked. Anson's "type" (the class name) is not a prop: fromPuck() gives it back.
 */
export function toPuck(page: PuckNode): Data {
	return {
		root: { props: unpackStyle(page) },
		content: (page.children ?? []).map((b) => ({ type: b.pucktype, props: unpackStyle(b) as any })),
	};
}

/**
 * Puck's Data as a story's page, io.oz.sdoc.puck.PuckNode, see {@link toPuck}, the {@link styleKeys}
 * packed into style; its refs, s_stories.refs, are the blocks' media, {@link pageRefs}.
 */
export function fromPuck(data: Data): PuckNode {
	const refs = pageRefs(data.content);
	return new PuckNode({
		...packStyle(data.root?.props ?? {}),
		pucktype: PuckNode.Type.page,
		id: 'root',
		refs: Object.keys(refs).length ? JSON.stringify(refs) : undefined,
		children: data.content.map(({ type, props }) => new PuckNode({ ...packStyle(props), pucktype: type as string } as any)),
	});
}

/**
 * Build the refs mape: {h_photos.pid → [referencing puck node id]}
 * @since 0.8.4
 */
export function pageRefs(content: Data['content'] | undefined): Record<string, string[]> {
	const refs: Record<string, string[]> = {};
	const ref = (pid: string | undefined, id: string) => {
		if (!pid) return;
		const ids = (refs[pid] ??= []);
		if (!ids.includes(id)) ids.push(id);
	};
	for (const { props } of content ?? []) {
		ref((props.media as AnTreeNode | undefined)?.id, props.id);
		for (const n of (props.items as AnTreeNode[] | undefined) ?? [])
			ref(n.id, props.id);
	}
	return refs;
}

/** The page without the media of pids: a Hero's media cleared, a Gallery's items removed. */
export function unref(data: Data, pids: string[]): Data {
	const gone = new Set(pids);
	return {
		...data,
		content: data.content.map((c) => {
			const { media, items } = c.props as { media?: AnTreeNode, items?: AnTreeNode[] };
			if (media && gone.has(media.id))
				return { ...c, props: { ...c.props, media: undefined } };
			if (items?.some((n) => gone.has(n.id)))
				return { ...c, props: { ...c.props, items: items.filter((n) => !gone.has(n.id)) } };
			return c;
		}),
	};
}

/**
 * Album nodes dropped on a block → the block's new props; undefined: ignored.
 *
 * - Gallery, HeroCarousel:
 *   a folder ('gallery' node) adds its children, the folder's images;
 * 	 a media ('p') adds itself;
 *   only those not in the gallery yet (by id), never replacing.
 * - Hero, SplitFeature: a media replaces its media; a folder is ignored.
 * - anything else: ignored.
 */
export function dropTo(pucktype: string, props: any, dropped: AnTreeNode[]): any | undefined {
	const isFolder = (n: AnTreeNode) => n.node?.nodetype === 'gallery';
	/**
	 * A media as kept in the page: the album node's type, id (the pid) and node, without the tree's
	 * own fields (level, indents, parent), which the synode's AnTreeNode can't take as the client has them.
	 */
	const media = (n: AnTreeNode) => ({ type: n.type, id: n.id, node: n.node }) as AnTreeNode;

	if (pucktype === PuckNode.Type.gallery || pucktype === PuckNode.Type.heroCarousel) {
		const items: AnTreeNode[] = [...(props.items ?? [])];
		const have = new Set(items.map((n) => n.id));
		for (const d of dropped)
			for (const s of isFolder(d) ? (d.node.children ?? []) : [d])
				if (!have.has(s.id)) { have.add(s.id); items.push(media(s)); }
		return items.length === (props.items ?? []).length ? undefined : { ...props, items };
	}

	if (pucktype === PuckNode.Type.hero || pucktype === PuckNode.Type.splitFeature) {
		const m = dropped.find((d) => !isFolder(d));
		return m ? { ...props, media: media(m) } : undefined;
	}

	return undefined;
}
