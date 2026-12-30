package io.oz.sdoc.htmlsrv;

import io.odysz.semantic.jprotocol.AnsonResp;

/**
 * Response of {@link UpdatesTier} to {@link UpdatesReq}.
 * 
 * @since 0.1.8
 */
public class UpdatesResp extends AnsonResp {
	public UpdateList updates;

	public UpdatesResp() { }

	public UpdatesResp updates(UpdateList l) {
		this.updates = l;
		return this;
	}
}
