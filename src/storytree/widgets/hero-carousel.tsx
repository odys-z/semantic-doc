import React, { type ReactNode } from "react";
import type { AnTreeNode } from "@anclient/semantier";
import { Carousel } from "react-responsive-carousel";
import "react-responsive-carousel/lib/styles/carousel.min.css";
import { MediaDrop } from "./media-drop";
import { regex } from "@anclient/anreact";
import type { Comprops } from "@anclient/anreact";
import type { ComponentConfig } from "@puckeditor/core";
import { withSrc } from "../story-tier";
import { type StoryBlockProps, blockFields, blockStyle } from "./story-block";

/**
 * A banner of slides, images or videos, with a title over it. Knows nothing about editors:
 * the media come with their src resolved (node.src), the title and subtitle as rendered nodes.
 */
export type HeroCarouselProps = {
	/** the album nodes, node.src and node.mime set by the caller */
	photos: AnTreeNode[];
	title?: ReactNode;
	subtitle?: ReactNode;
	autoPlay?: boolean;
	/** ms, default 4000 */
	interval?: number;
	height?: React.CSSProperties['height'];
	/** shown when there is no media, e.g. an editor's hint */
	empty?: ReactNode;
};

type HeroCarouselState = { ix: number, paused: boolean };

export class AnHeroCarousel extends React.Component<Comprops & HeroCarouselProps, HeroCarouselState> {
	state: HeroCarouselState = { ix: 0, paused: false };

	isVideo(ix: number): boolean {
		// const n = this.props.photos?.[ix];
		// return regex.mime2type(String(n?.node?.mime ?? '')) === 'video';
		const kind = regex.mime2type(String(this.props.photos?.[ix]?.node?.mime ?? ''));
		return kind === 'video' || kind === 'audio';
	}

	isAudio(ix: number): boolean {
		return regex.mime2type(String(this.props.photos?.[ix]?.node?.mime ?? '')) === 'audio';
	}

	componentDidMount() {
		if (this.isVideo(0)) this.setState({ paused: true });
	}

	/** new photos: keep the slide if it is still there; no remount needed */
	componentDidUpdate(prev: HeroCarouselProps) {
		if (prev.photos === this.props.photos) return;
		const ix = this.state.ix < (this.props.photos?.length ?? 0) ? this.state.ix : 0;
		const paused = this.isVideo(ix);
		if (ix !== this.state.ix || paused !== this.state.paused)
			this.setState({ ix, paused });
	}

	/** a video stops the sliding until it ends */
	onChange = (ix: number) => this.setState({ ix, paused: this.isVideo(ix) });

	next = () => {
		const n = this.props.photos?.length ?? 0;
		if (n) this.onChange((this.state.ix + 1) % n);
	};

	render() {
		const { photos, autoPlay, interval = 4000, title, subtitle, height, empty } = this.props;
		return (
		<div className='an-hero-carousel' style={{ height }}>
			{photos?.length
			  ? <Carousel selectedItem={this.state.ix} onChange={this.onChange}
					autoPlay={!!autoPlay && !this.state.paused} interval={interval} infiniteLoop
					stopOnHover showThumbs={false} showStatus={false} showIndicators={photos.length > 2}>
				{photos.map((n, x) => {
					const src = String(n.node?.src ?? '');
					return (
					<div key={n.id ?? x} className='an-hero-slide'>
						{this.isAudio(x)
						  ? <audio src={src} controls onEnded={this.next} />
						  : this.isVideo(x)
						  ? <video src={src} controls muted playsInline onEnded={this.next} />
						  : <img src={src} loading='lazy' alt={String(n.node?.docname ?? n.id ?? '')} />}
					</div>);
				})}
			  </Carousel>
			  : empty}
			{(title || subtitle) &&
			  <div className='an-hero-text'>{title}{subtitle}</div>}
		</div>);
	}
}

export type HeroCarouselBlock = {
	title?: string, subtitle?: string,
	/** the album nodes dropped, see dropTo() */
	items?: AnTreeNode[],
	autoPlay?: boolean, interval?: number,
};

export const HeroCarousel: ComponentConfig<StoryBlockProps & HeroCarouselBlock> = {
	/** for a block added from the drawer; a template's or saved page's blocks keep their own props */
	defaultProps: { items: [], autoPlay: true, interval: 4000 },
	fields: {
		...blockFields,
		title:    { type: 'text', label: 'title', contentEditable: true },
		subtitle: { type: 'text', label: 'subtitle', contentEditable: true },
		autoPlay: { type: 'radio', label: 'auto play',
		            options: [{ label: 'on', value: true }, { label: 'off', value: false }] },
		interval: { type: 'number', label: 'interval (ms)', min: 1000, step: 500 },
	},
	render: ({ id, title, subtitle, items, autoPlay, interval, bg, puck }) => (
		<MediaDrop onDrop={(dropped) => puck.metadata.onDrop?.(id, dropped)}>
			<div className='sdoc-story-hero sdoc-story-hero-banner'
				style={blockStyle({ bg })}>
				<AnHeroCarousel photos={withSrc(items as AnTreeNode[] | undefined, puck.metadata.mediaSrc)}
					title={<h1 className='sdoc-story-editable'>{title}</h1>}
					subtitle={(puck.isEditing || subtitle) && <p className='sdoc-story-editable'>{subtitle}</p>}
					autoPlay={(autoPlay ?? true) && !puck.isEditing} interval={interval ?? 4000}
					empty={puck.isEditing && <div className='sdoc-story-hint'>Drop media or a folder here</div>} />
			</div>
		</MediaDrop>),
};
