import { Anson, type AnTreeNode } from '@anclient/semantier';

/**
 * io.oz.sdoc.puck.PuckNode: a story's page, and each block of it, {pucktype, id, ...props, children}.
 * "pucktype", not "type", which is Anson's (the class name).
 *
 * Media are the album tree's nodes as dropped, AnTreeNode: id the h_photos pid while editing;
 * node.synuid, the record's io_oz_synuid, set by the synode when the story is committed.
 */
export class PuckNode extends Anson {
	static __type__ = 'io.oz.sdoc.puck.PuckNode';

	/** io.oz.sdoc.puck.PuckNode.Type, values of {@link PuckNode.pucktype} */
	static Type = {
		page: 'page',
		hero: 'Hero',
		text: 'Text',
		gallery: 'Gallery',
		heroCarousel: 'HeroCarousel',
		splitFeature: 'SplitFeature',
		spacer: 'Spacer',
	} as const;

	/** see {@link PuckNode.Type} */
	pucktype!: string;
	/** Puck's id: "root" of the page, e.g. "Hero-1" of a block */
	id!: string;

	/** page: the template started from, e.g. "pm-0" */
	template?: string;
	/** page, Hero */
	title?: string;
	/** page, Hero */
	subtitle?: string;
	/** Text */
	content?: string;
	/** Gallery */
	layout?: string;

	/**
	 * Json of the node's other props, the editor's styleKeys (story-config.tsx): s_stories.style of
	 * the page, s_storynodes.style of a block. The fields below are those props as Puck has them,
	 * unpacked by toPuck(), packed by fromPuck(); a template may give them as they are.
	 */
	style?: string;

	/** page: the page's background and text color, css colors (story-config.tsx root) */
	bg?: string;
	/** page */
	fg?: string;
	/** SplitFeature: the media's side, 'left' (default) or 'right' */
	side?: string;
	/** Spacer: px */
	height?: number;
	/** HeroCarousel */
	autoPlay?: boolean;
	/** HeroCarousel: ms */
	interval?: number;

	/** Hero, SplitFeature: the album node dropped (a media) */
	media?: AnTreeNode;
	/** Gallery, HeroCarousel: the album nodes dropped, a folder's children */
	items?: AnTreeNode[];

	/**
	 * page: the album media the blocks use, json of a map, h_photos pid → block ids, e.g.
	 * {"0001": ["Hero-1", "Gallery-1"]}; s_stories.refs, set by fromPuck() (story-config.tsx).
	 */
	refs?: string;

	/** page: the blocks */
	children?: PuckNode[];

	constructor(opts: Partial<Omit<PuckNode, 'type'>> & { pucktype: string, id: string }) {
		super(PuckNode.__type__);
		Object.assign(this, opts);
	}
}

/**
 * A Puck template of stories: the page a new story starts from. Loaded by the app from its resources,
 * {@link loadTemplates}, e.g. album-web's res-vol/story/templates.json; {@link templates} if not there.
 */
export type StoryTemplate = {
	id: string;
	name: string;
	data: PuckNode;
	/**
	 * The template's illustration, a gif, relative to the templates' folder in templates.json,
	 * named [template id]-[width]x[height].gif, e.g. "pm-0-216x132.gif", so that a template's
	 * resources, in one folder with others', go together by name; as loaded, its path,
	 * e.g. "res-vol/story/pm-0-216x132.gif".
	 */
	gif?: string;
};

export const templates: StoryTemplate[] = [
	{
		id: 'pm-0',
		name: 'No.1 Seedings',
		data: new PuckNode({
			pucktype: PuckNode.Type.page, id: 'root', template: 'pm-0', title: 'No.1 PM Story', subtitle: '',
			children: [
				new PuckNode({ pucktype: PuckNode.Type.hero, id: 'Hero-1', title: 'No.1 PM Story - Banner', subtitle: '' }),
				new PuckNode({ pucktype: PuckNode.Type.text, id: 'Text-1', content: '' }),
				new PuckNode({ pucktype: PuckNode.Type.gallery, id: 'Gallery-1', items: [], layout: 'rows' }),
				new PuckNode({ pucktype: PuckNode.Type.text, id: 'Text-2', content: '' }),
			],
		}),
	},
];

export interface GifSize {
	width: number;
	height: number;
	aspectRatio: string;
}

export function parseGifDimensions(gif?: string): GifSize | undefined {
	if (!gif) return undefined;
	const match = gif.match(/-(\d+)x(\d+)\.gif(?:$|[?#])/i);
	if (!match) return undefined;

	const width = Number(match[1]);
	const height = Number(match[2]);
	if (!width || !height) return undefined;

	return {
		width,
		height,
		aspectRatio: `${width} / ${height}`,
	};
}

/** the templates loaded, by folder: once a session, see {@link loadTemplates} */
const loaded: { [folder: string]: Promise<StoryTemplate[]> } = {};

export function validateTemplates (tmpl: StoryTemplate): string | undefined {
	if (!tmpl?.id) return 'Template missing required "id".';
	if (!tmpl?.name) return `Template "${tmpl?.id ?? '(unknown)'}" missing required "name".`;
	const d = tmpl.data as unknown as Record<string, unknown> | undefined;
	if (!d || typeof d !== 'object') return `Template "${tmpl.id}" missing "data" object.`;
	if (typeof d.pucktype !== 'string' || !d.pucktype) {
		return `Template "${tmpl.id}" data missing required "pucktype" (got ${String(d.pucktype)}).`;
	}
	if (typeof d.id !== 'string' || !d.id) {
		return `Template "${tmpl.id}" data missing required "id" (got ${String(d.id)}).`;
	}
	if (d.pucktype === 'page' && !Array.isArray(d.children)) {
		return `Page template "${tmpl.id}" data missing "children" array (found keys: ${Object.keys(d).join(', ')}).`;
	}
	return undefined;
};

/**
 * Load the templates of an app's resources, [folder]/templates.json, a json array of
 * {@link StoryTemplate}, the pages with their Anson types (io.oz.sdoc.puck.PuckNode).
 * Kept for the session: loaded once (the browser caches the files, and its gifs). If they can't be
 * loaded, the built-in {@link templates}.
 *
 * @param folder e.g. 'res-vol/story', as album-web's res-vol/lang.json
 * @returns the templates, their gif as a path, e.g. 'res-vol/story/pm-0.gif'
 */
export function loadTemplates(folder: string): Promise<StoryTemplate[]> {
	/** a page of the json as a PuckNode, with its blocks */
	const page = (n: PuckNode): PuckNode => new PuckNode({ ...n, children: n.children?.map(page) });

	return loaded[folder] ??= fetch(`${folder}/templates.json`)
		.then((r) => r.ok ? r.json() : Promise.reject(r))
		.then((ts: StoryTemplate[]) => ts.map((t) =>
			({ ...t, data: page(t.data), gif: t.gif && `${folder}/${t.gif}` })))
		.catch((e) => {
			console.warn(`Story templates can't be loaded from ${folder}, the built-in ones are used.`, e);
			delete loaded[folder]; // tried again next time
			return templates;
		});
}
