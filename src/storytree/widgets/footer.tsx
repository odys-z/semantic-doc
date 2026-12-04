import type { ComponentConfig } from "@puckeditor/core";
import { blockFields, blockStyle, type StoryBlockProps } from "./story-block";
import React from "react";
import { link } from "fs/promises";
import QRCode from "react-qr-code";


export class StoryFooter extends React.Component<StoryBlockProps & { qr?: boolean, isEditing: boolean }> {
    state = { note: '' };

    render() {
        const { isEditing, qr, style } = this.props; 

        if (isEditing && !qr) {
            return (
                <footer className='sdoc-story-footer sdoc-story-footer-editing' style={style}>
    				{qr && <div className='sdoc-story-qr sdoc-story-qr-reserved'>QR</div>}
    				<span>{qr ? 'QR code and Share' : 'Share'}, of the published page</span>
    			</footer>
            );
        }
        return (
		<footer className='sdoc-story-footer' style={style}>
			{qr && link && <QRCode value={link} size={128} />}
			<button type='button' className='sdoc-story-share' onClick={onShare}>
				<svg viewBox='0 0 24 24' width='18' height='18' aria-hidden='true'>
					<path fill='currentColor' d='M18 16.1c-.8 0-1.4.3-2 .8l-7.1-4.2c.1-.2.1-.5.1-.7s0-.5-.1-.7L16 7.2c.5.5 1.2.8 2 .8 1.7 0 3-1.3 3-3s-1.3-3-3-3-3 1.3-3 3c0 .2 0 .5.1.7L8 9.8C7.5 9.3 6.8 9 6 9c-1.7 0-3 1.3-3 3s1.3 3 3 3c.8 0 1.5-.3 2-.8l7.1 4.2c-.1.2-.1.4-.1.6 0 1.6 1.3 2.9 2.9 2.9s2.9-1.3 2.9-2.9-1.2-2.9-2.8-2.9z' />
				</svg>
				Share
			</button>
			{this.state.note && <span className='sdoc-story-share-note' role='status'>{this.state.note}</span>}
			{link && <a className='sdoc-story-link' href={link}>{link}</a>}
		</footer>);
    }
}

export const Footer: ComponentConfig<StoryBlockProps & { qr?: boolean }> = {
	defaultProps: { qr: true },
	fields: {
		...blockFields,
		qr: { type: 'radio', label: 'QR code', options: [{ label: 'show', value: true }, { label: 'hide', value: false }] },
	},
	render: ({ bg, qr, puck }) =>
		<StoryFooter isEditing={puck.isEditing} qr={qr !== false} style={blockStyle({ bg })} />,
};