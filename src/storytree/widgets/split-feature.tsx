/**
 * SplitFeature, a story block: a media on one side, a title and text on the other; stacked, the
 * media first, on a narrow screen (story.css). A media dropped replaces its media (dropTo()).
 *
 * @since 0.1.8
 */
import React from 'react';
import type { ComponentConfig } from '@puckeditor/core';
import type { AnTreeNode } from '@anclient/semantier';

import { MediaDrop } from './media-drop';
import { withSrc } from '../story-tier';
import { type StoryBlockProps, MediaView, blockFields, blockStyle } from './story-block';

export type SplitFeatureBlock = {
	title?: string,
	content?: string,
	/** the album node dropped, see dropTo() */
	media?: AnTreeNode,
	/** the media's side, default left */
	side?: 'left' | 'right',
};

export const SplitFeature: ComponentConfig<StoryBlockProps & SplitFeatureBlock> = {
	defaultProps: { side: 'left' },
	fields: {
		...blockFields,
		title:   { type: 'text', label: 'title', contentEditable: true },
		content: { type: 'textarea', label: 'text', contentEditable: true },
		side:    { type: 'radio', label: 'media side',
		           options: [{ label: 'left', value: 'left' }, { label: 'right', value: 'right' }] },
	},
	render: ({ id, bg, title, content, media, side, puck }) => {
		const m = media && withSrc([media as AnTreeNode], puck.metadata.mediaSrc)[0];
		return (
		<MediaDrop onDrop={(dropped) => puck.metadata.onDrop?.(id, dropped)}>
			<div className={`sdoc-story-split sdoc-story-split-${side ?? 'left'}`} style={blockStyle({ bg })}>
				<div className='sdoc-story-split-media'>
					{m ? <MediaView n={m} />
					   : puck.isEditing && <div className='sdoc-story-hint'>Drop a media here</div>}
				</div>
				<div className='sdoc-story-split-text'>
					<h2 className='sdoc-story-editable'>{title}</h2>
					<div className='sdoc-story-text sdoc-story-editable'>{content}</div>
				</div>
			</div>
		</MediaDrop>);
	},
};
