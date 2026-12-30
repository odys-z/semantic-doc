package io.oz.sdoc.htmlsrv;

import static io.odysz.common.LangExt.eq;

import java.io.IOException;

import io.odysz.common.Utils;
import io.odysz.semantic.jprotocol.AnsonMsg;
import io.odysz.semantic.jprotocol.AnsonMsg.MsgCode;
import io.odysz.semantic.jprotocol.IPort;
import io.odysz.semantic.jserv.ServPort6;
import io.odysz.semantics.x.SemanticException;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletResponse;

/**
 * html-service's port of the published pages' {@link UpdateList}, for update-portal's page,
 * web-dist/update/index.html (semantic-doc/update-portal, by @anclient/semantier). No session:
 * the visitors of the published pages.
 *
 * <ul>
 * <li>{@link UpdatesReq.A#list}, month null: the first page, {@link ResPathsTier#updates()}</li>
 * <li>{@link UpdatesReq.A#list}, month: the month's, asked of the local synode,
 *     {@link ResPathsTier#queryUpdates(String)}</li>
 * </ul>
 * Created by {@link ResPathsTier}, at html-service's port {@link #port}, e.g. io.oz.srv.respaths.HtmlPort.updates.
 *
 * @since 0.1.8
 */
public class UpdatesTier extends ServPort6<UpdatesReq> {
	private static final long serialVersionUID = 1L;

	/** name of the port, found by {@link IPort#valof(String)} of html-service's ports */
	public static final String port = "updates";
	/** url of the port */
	public static final String url = "updates.less";

	final ResPathsTier tier;

	/**
	 * @param p html-service's port, url must be {@link #url}
	 * @param tier the published pages
	 */
	public UpdatesTier(IPort p, ResPathsTier tier) throws SemanticException {
		super(p);
		if (p == null || !eq(url, p.url()))
			throw new SemanticException("The port of UpdatesTier must be at url %s, but is %s.", url, p == null ? null : p.url());
		this.tier = tier;
	}

	@Override
	protected void onGet(AnsonMsg<UpdatesReq> msg, HttpServletResponse resp)
			throws ServletException, IOException, SemanticException {
		onPost(msg, resp);
	}

	@Override
	protected void onPost(AnsonMsg<UpdatesReq> msg, HttpServletResponse resp)
			throws ServletException, IOException, SemanticException {
		UpdatesReq req = msg.body(0);
		if (req == null || !eq(UpdatesReq.A.list, req.a())) {
			write(resp, err(MsgCode.exSemantic, "Updates tier: request.a, %s, can not be handled.", req == null ? null : req.a()));
			return;
		}

		if (req.month == null) {
			write(resp, ok(new UpdatesResp().updates(tier.updates())));
			return;
		}

		if (!req.month.matches("\\d{4}-\\d{2}")) {
			write(resp, err(MsgCode.exSemantic, "Updates tier: month must be yyyy-MM, but is %s.", req.month));
			return;
		}

		try {
			write(resp, ok(new UpdatesResp().updates(tier.queryUpdates(req.month))));
		} catch (Exception e) {
			Utils.warn("[UpdatesTier] Can't ask the synode for %s. %s: %s", req.month, e.getClass().getName(), e.getMessage());
			write(resp, err(MsgCode.exIo, "The month %s isn't available now.", req.month));
		}
	}
}
