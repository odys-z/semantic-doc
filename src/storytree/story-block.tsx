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
import type { CustomField } from '@puckeditor/core';

/** The props every story block has. */
export type StoryBlockProps = {
	/** this block's background, a css color; else the page's, var(--story-bg) */
	bg?: string;
};

/** A color input, Puck's custom field. */
export const colorField = (label: string): CustomField<string | undefined> => ({
	type: 'custom', label,
	render: ({ value, onChange }) =>
		<input type='color' value={value ?? '#ffffff'} onChange={(e) => onChange(e.target.value)} />,
});

/** The fields of {@link StoryBlockProps}, spread into each block's fields. */
export const blockFields = {
	bg: colorField('background'),
};

/** The style of a block's outer element, from {@link StoryBlockProps}. */
export const blockStyle = ({ bg }: StoryBlockProps): React.CSSProperties => ({
	background: bg ?? 'var(--story-bg)',
});
