/**
 * The base of all story blocks' props, for Puck's ComponentConfig.
 *
 * A block's props are a PuckNode's fields (templates.ts), as toPuck() gives them; Puck adds its own,
 * id and puck, to render(). Each block's own props extend {@link StoryBlockProps}:
 *
 *     const Hero: ComponentConfig<StoryBlockProps & { title?: string, media?: AnTreeNode }> = {
 *         fields: { ...blockFields, title: {...} },
 *         render: ({ id, bg, title, puck }) => <div style={blockStyle({ bg })}>...</div>,
 *     };
 *
 * (Not a generic alias, StoryBlock<P> = ComponentConfig<StoryBlockProps & P>: Puck's ComponentConfig
 * checks its props type exactly, which an unresolved P can't pass.)
 *
 * Not anreact's Comprops: its index signature ([prop]: any) takes any prop, a misspelt one too,
 * and its fields (tier, ssInf, classes, ...) are not a block's.
 *
 * @since 0.1.8
 */
import React from 'react';
import { FieldLabel, type CustomField } from '@puckeditor/core';
import type { AnTreeNode } from '@anclient/semantier';
import { regex } from '@anclient/anreact';

/** The props every story block has. */
export type StoryBlockProps = {
	/** this block's background, a css color; else the page's, var(--story-bg) */
	bg?: string;

	isEditing?: boolean;
};

/** A color input, Puck's custom field, with its label (Puck doesn't label custom fields). */
export const colorField = (label: string): CustomField<string | undefined> => ({
	type: 'custom', label,
	render: ({ value, onChange }) =>
		<FieldLabel label={label}>
			<input type='color' value={value ?? '#ffffff'} onChange={(e) => onChange(e.target.value)} />
		</FieldLabel>,
});

/** The fields of {@link StoryBlockProps}, spread into each block's fields. */
export const blockFields = {
	bg: colorField('background'),
};

/** The style of a block's outer element, from {@link StoryBlockProps}. */
export const blockStyle = ({ bg }: StoryBlockProps): React.CSSProperties => ({
	background: bg ?? 'var(--story-bg)',
});

/** An album node, its src resolved (node.src), as an img or a video, by its mime. */
export function MediaView({ n, className }: { n: AnTreeNode, className?: string }) {
	const src = String(n.node?.src ?? '');
	const kind = regex.mime2type(String(n.node?.mime ?? ''));
	return kind === 'video'
		? <video className={className} src={src} controls playsInline />
		: kind === 'audio' ? <audio className={className} src={src} controls preload='metadata' />
		: <img className={className} src={src} alt={String(n.node?.docname ?? n.id)} />;
}
