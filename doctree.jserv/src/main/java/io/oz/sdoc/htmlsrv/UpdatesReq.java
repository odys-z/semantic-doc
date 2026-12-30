package io.oz.sdoc.htmlsrv;

import io.odysz.semantic.jprotocol.AnsonBody;
import io.odysz.semantic.jprotocol.AnsonMsg;

/**
 * Request of update-portal (semantic-doc/update-portal, by @anclient/semantier) to html-service's port
 * {@link UpdatesTier}, for the published pages' {@link UpdateList}. No session.
 * Answered with {@link UpdatesResp}.
 * 
 * @since 0.1.8
 */
public class UpdatesReq extends AnsonBody {

	public static class A {
		/**
		 * The update list: {@link UpdatesReq#month} null, the first page, update-portal's index.json
		 * written by {@link ResPathsTier}; else the month's, asked of the local synode.
		 */
		public static final String list = "r/list";
	}

	/** for {@link A#list}: e.g. "2026-10"; null: the first page */
	public String month;

	public UpdatesReq month(String month) {
		this.month = month;
		return this;
	}

	public UpdatesReq() {
		super(null, null);
	}

	public UpdatesReq(AnsonMsg<? extends AnsonBody> parent, String uri) {
		super(parent, uri);
	}
}
