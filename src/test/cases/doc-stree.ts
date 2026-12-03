/**
 * doctree/doc-stree: requests as doctree.jserv reads them, the client's copy of the
 * table's rules (which buttons are greyed out), and replacing a received subtree.
 * Not serializer cases, so they have their own runner, runDocstree().
 */
import { AnsonMsg, TreeModify } from '@anclient/semantier';
import {
	DocNode, DoctreeReq, DoctreeResp, RstFile, StreeDoctier, insertMod, moveMod, removeMod, replaced, type DocTreeNode, type MoveOp,
} from '../../doctree/doc-stree';
import { PuckNode, templates } from '../../storytree/templates';
import { fromPuck, toPuck } from '../../storytree/story-config';
import type { Result } from '../runner';

/** a tree node, server shaped: node fields as strings */
const t = (nid: string, kind: string, children?: DocTreeNode[], level = 0): DocTreeNode =>
	({ type: 'io.odysz.semantic.DA.DatasetCfg$AnTreeNode', id: nid, level,
	   node: { nid, docId: 'd', sort: '1', kind, ptext: nid, children } }) as unknown as DocTreeNode;

/**
 *  d   doc
 *    s1  section: p1, p2
 *    p3  p
 */
const forest = () => [t('d', 'doc', [t('s1', 'section', [t('p1', 'p', [], 2), t('p2', 'p', [], 2)], 1), t('p3', 'p', [], 1)])];

/** the buttons not greyed out of each node, e.g. "p1: down outdent remove" */
const enabled = (f: DocTreeNode[], nid: string) => {
	const ops: MoveOp[] = ['up', 'down', 'indent', 'outdent'];
	return [nid + ':', ...ops.filter((op) => moveMod(f, nid, op)), ...(removeMod(f, nid) ? ['remove'] : [])].join(' ');
};

const json = (o: unknown) => JSON.stringify(JSON.parse(JSON.stringify(o)));

const cases: { name: string; actual: () => string; expected: string }[] = [
	{
		name: 'doc-stree: c/commit request with the RST files, as doctree.jserv reads it',
		actual: () => {
			const files = [new RstFile({ nid: 'd', path: 'index.rst', name: 'index', rst: 'Doc\n===\n', media: ['image1.png'] })];
			const r = JSON.parse(JSON.stringify(new DoctreeReq('/sdoc', DoctreeReq.A.commit, { docId: 'd', rstFiles: files })));
			return json({ type: r.type, a: r.a, docId: r.docId, rstFiles: r.rstFiles });
		},
		expected: '{"type":"io.oz.sdoc.tier.DoctreeReq","a":"c/commit","docId":"d","rstFiles":[{"type":"io.oz.sdoc.rst.RstFile",'
				+ '"nid":"d","path":"index.rst","name":"index","rst":"Doc\\n===\\n","media":["image1.png"]}]}',
	},
	{
		name: 'doc-stree: c/publish, d/publish requests, as doctree.jserv reads them',
		actual: () => json([DoctreeReq.A.publish, DoctreeReq.A.unpublish].map((a) => {
			const r = JSON.parse(JSON.stringify(new DoctreeReq('/sdoc', a, { docId: 'd' })));
			return { type: r.type, a: r.a, docId: r.docId };
		})),
		expected: '[{"type":"io.oz.sdoc.tier.DoctreeReq","a":"c/publish","docId":"d"},'
				+ '{"type":"io.oz.sdoc.tier.DoctreeReq","a":"d/publish","docId":"d"}]',
	},
	{
		name: 'doc-stree: u/page request, the page as puckpage (not page, QueryReq\'s paging index), as doctree.jserv reads it',
		actual: () => {
			const page = new PuckNode({ pucktype: PuckNode.Type.page, id: 'root', title: 'Spring Trip', children: [
				new PuckNode({ pucktype: PuckNode.Type.text, id: 'Text-1', content: 'Three days in the tea hills' })] });
			const r = JSON.parse(JSON.stringify(new DoctreeReq('/sdoc', DoctreeReq.A.savePage, { puckpage: page })));
			return json({ type: r.type, a: r.a, page: r.page, puckpage: r.puckpage });
		},
		expected: '{"type":"io.oz.sdoc.tier.DoctreeReq","a":"u/page","page":0,"puckpage":{"type":"io.oz.sdoc.puck.PuckNode",'
				+ '"pucktype":"page","id":"root","title":"Spring Trip","children":[{"type":"io.oz.sdoc.puck.PuckNode",'
				+ '"pucktype":"Text","id":"Text-1","content":"Three days in the tea hills"}]}}',
	},
	{
		name: 'doc-stree: a template through Puck and back, PuckNodes with the template id, no "type" in Puck\'s props',
		actual: () => {
			const data = toPuck(templates[0].data);
			const back = fromPuck(data);
			return json({ root: data.root.props, block0: data.content[0], back: back.children!.map((c) => c.type + ' ' + c.pucktype),
				type: back.type, template: back.template });
		},
		expected: '{"root":{"id":"root","template":"pm-0","title":"My PM Story by 12 Videos","subtitle":""},'
				+ '"block0":{"type":"Hero","props":{"id":"Hero-1","title":"My PM Story by 12 Videos","subtitle":""}},'
				+ '"back":["io.oz.sdoc.puck.PuckNode Hero","io.oz.sdoc.puck.PuckNode Text","io.oz.sdoc.puck.PuckNode Gallery",'
				+ '"io.oz.sdoc.puck.PuckNode Text"],"type":"io.oz.sdoc.puck.PuckNode","template":"pm-0"}',
	},
	{
		name: 'story-config: the page\'s and blocks\' other props packed into style (fromPuck) and back (toPuck)',
		actual: () => {
			const page = fromPuck({
				root: { props: { title: 'Dark', bg: '#101010', fg: '#eeeeee' } },
				content: [
					{ type: 'Spacer', props: { id: 'Spacer-1', height: 96 } },
					{ type: 'SplitFeature', props: { id: 'SplitFeature-1', title: 'Shaders', side: 'right' } },
					{ type: 'Text', props: { id: 'Text-1', content: 'no style' } },
				],
			});
			const back = toPuck(page);
			return json({ page: { style: page.style, bg: (page as any).bg },
				blocks: page.children!.map((b) => b.style ?? null),
				root: back.root.props, block0: back.content[0].props, block1: back.content[1].props });
		},
		expected: '{"page":{"style":"{\\"bg\\":\\"#101010\\",\\"fg\\":\\"#eeeeee\\"}"},'
				+ '"blocks":["{\\"height\\":96}","{\\"side\\":\\"right\\"}",null],'
				+ '"root":{"id":"root","title":"Dark","bg":"#101010","fg":"#eeeeee"},'
				+ '"block0":{"id":"Spacer-1","height":96},"block1":{"id":"SplitFeature-1","title":"Shaders","side":"right"}}',
	},
	{
		name: 'doc-stree: u/tree request, as doctree.jserv reads it',
		actual: () => {
			const r = JSON.parse(JSON.stringify(new DoctreeReq('/sdoc', DoctreeReq.A.modify, { docId: 'd', mod: TreeModify.indent('p3') })));
			return json({ type: r.type, a: r.a, uri: r.uri, docId: r.docId, mod: r.mod });
		},
		expected: '{"type":"io.oz.sdoc.tier.DoctreeReq","a":"u/tree","uri":"/sdoc","docId":"d",'
				+ '"mod":{"type":"io.odysz.semantic.ext.TreeModify","op":"indent","nid":"p3"}}',
	},
	{
		name: 'doc-stree: u/node request, a DocNode',
		actual: () => json(new DoctreeReq('/sdoc', DoctreeReq.A.update,
				{ docId: 'd', node: new DocNode({ nid: 'p1', tipjson: '{}', rstext: '{}', rstver: 1 }) }).node),
		expected: '{"type":"io.oz.sdoc.docx.DocxNode","nid":"p1","tipjson":"{}","rstext":"{}","rstver":1}',
	},
	{
		name: 'doc-stree: r/res url, for an img (GET of doctree206.serv, the request as anson64)',
		actual: () => {
			// a client as far as resSrc() uses it
			const client = {
				userReq: (uri: string, port: string, body: DoctreeReq) => ({ port, header: { ssid: 'ss-1' }, body: [body] }),
				an: { servUrl: (port: string) => 'http://synode/jserv-album/' + port },
			};
			const tier = new StreeDoctier(client as never, '/album/sys', 'doctree.serv', 'doctree206.serv');
			const src = tier.resSrc('X.0001', 'image1.png')!;
			const [url, q] = src.split('?anson64=');
			const bytes = Uint8Array.from(atob(decodeURIComponent(q)), (c) => c.charCodeAt(0));
			const msg = JSON.parse(new TextDecoder().decode(bytes));
			const b = msg.body[0];
			return [url, msg.port, msg.header.ssid, b.type, b.a, b.docId, b.res,
				tier.resSrc('X.0001', 'image1.png') === src, new StreeDoctier(client as never, '/u', 'doctree.serv').resSrc('X.0001', 'a.png')].join(' ');
		},
		expected: 'http://synode/jserv-album/doctree206.serv doctree206.serv ss-1 io.oz.sdoc.tier.DoctreeReq r/res X.0001 image1.png true ',
	},
	{
		name: 'doc-stree: greyed out by the rules (holders doc, section; fixed roots)',
		actual: () => ['d', 's1', 'p1', 'p2', 'p3'].map((n) => enabled(forest(), n)).join(' | '),
		expected: 'd: | s1: down remove | p1: down outdent remove | p2: up outdent remove | p3: up indent remove',
	},
	{
		name: 'doc-stree: insert, where it goes',
		actual: () => {
			const f = forest();
			const at = (nid: string, kind: 'p' | 'section') => { const m = insertMod(f, nid, kind); return m ? `${m.at} ${m.nid}` : '-'; };
			return [at('d', 'section'), at('s1', 'p'), at('s1', 'section'), at('p1', 'p')].join(', ');
		},
		expected: 'last d, first s1, after s1, after p1',
	},
	{
		name: 'doc-stree: the received subtree replaces the node, in its place',
		actual: () => {
			const f = forest();
			const resp = new DoctreeResp({ root: 's1', forest: [t('s1', 'section', [t('p2', 'p'), t('p1', 'p')])] });
			const g = replaced(f, resp)!;
			const s1 = g[0].node.children![0];
			return `${s1.node.children!.map((k) => k.id).join(' ')}; levels ${s1.level} ${s1.node.children![0].level}`;
		},
		expected: 'p2 p1; levels 1 2',
	},
	{
		name: 'doc-stree: the whole forest, or reload',
		actual: () => {
			const whole = replaced(forest(), new DoctreeResp({ forest: [t('d', 'doc')] }))!;
			const lost = replaced(forest(), new DoctreeResp({ root: 'x', forest: [t('x', 'p')] }));
			return `${whole.length} ${whole[0].node.children ?? 'no children'}; ${lost === undefined ? 'reload' : 'patched'}`;
		},
		expected: '1 no children; reload',
	},
	{
		name: 'doc-stree: DoctreeResp from the server, rejected',
		actual: () => {
			const msg = new AnsonMsg({ type: 'io.odysz.semantic.jprotocol.AnsonMsg', code: 'ok', port: 'doctree.serv',
				body: [{ type: 'io.oz.sdoc.tier.DoctreeResp', rejected: 'holder', forest: null, doc: { docId: 'd', dirty: true } }] });
			const r = msg.Body() as DoctreeResp;
			return `${r instanceof DoctreeResp} ${r.rejected === TreeModify.Rejected.holder} ${r.doc?.dirty}`;
		},
		expected: 'true true true',
	},
];

export function runDocstree(): Result[] {
	return cases.map((c) => {
		try {
			const actual = c.actual();
			return { name: c.name, pass: actual === c.expected, expected: c.expected, actual, rst: '' };
		} catch (e) {
			return { name: c.name, pass: false, expected: c.expected, actual: '', rst: '', error: String(e) };
		}
	});
}
