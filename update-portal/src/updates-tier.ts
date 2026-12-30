import { AnsonBody, AnsonMsg, AnsonResp, Inseclient, Protocol } from "@anclient/semantier";

/** html-service's port of the update list, Java io.oz.srv.respaths.HtmlPort.updates */
export const UpdatesPort = {
  updates: "updates.less",
} as const;

/**
 * An item of the update list, Java io.oz.sdoc.htmlsrv.UpdateItem (semantic-doc/doctree.jserv).
 */
export interface UpdateItem {
  type?: string;
  id?: string;
  /** "doc" | "story" */
  category?: string;
  title?: string;
  summary?: string;
  creator?: string;
  url?: string;
  image?: string;
  tags?: string[];
  updatedAt?: string;
}

/**
 * The update list, Java io.oz.sdoc.htmlsrv.UpdateList: the pages updated since `since` (the first page:
 * the last 30 days), and the first page's older months with updates, "yyyy-MM:count".
 */
export interface UpdateList {
  type?: string;
  since?: string;
  months?: string[];
  updates?: UpdateItem[];
  total?: number;
  writtenAt?: string;
}

/** Java io.oz.sdoc.htmlsrv.UpdatesReq */
export class UpdatesReq extends AnsonBody {
  static __type__ = "io.oz.sdoc.htmlsrv.UpdatesReq";

  /** io.oz.sdoc.htmlsrv.UpdatesReq.A */
  static A = {
    /** the update list: month absent, the first page; else the month's → updates */
    list: "r/list",
  } as const;

  /** for list: e.g. "2026-10"; absent: the first page */
  month?: string;

  constructor(uri: string, month?: string) {
    super({ uri, type: UpdatesReq.__type__, a: UpdatesReq.A.list });
    if (month) {
      this.month = month;
    }
  }
}

/** Java io.oz.sdoc.htmlsrv.UpdatesResp */
export class UpdatesResp extends AnsonResp {
  static __type__ = "io.oz.sdoc.htmlsrv.UpdatesResp";

  updates?: UpdateList;

  constructor(json: any) {
    super({ ...json, type: UpdatesResp.__type__ });
    this.updates = json.updates;
  }
}
Protocol.registerBody(UpdatesResp.__type__, function (json) {
  return new UpdatesResp(json);
});

/** Lists the update list, the first page or a month's. */
export interface UpdateLister {
  list(month: string | undefined, ok: (l: UpdateList) => void, err: (msg: string) => void): void;
}

/** html-service's update list tier, doctree.jserv's io.oz.sdoc.htmlsrv.UpdatesTier; no session. */
export class UpdatesTier implements UpdateLister {
  /**
   * @param client the client of html-service, e.g. new Inseclient({urlRoot: the page's origin})
   * @param uri function uri
   * @param port the port's value, {@link UpdatesPort.updates}
   */
  constructor(
    readonly client: Inseclient,
    readonly uri: string = "/update",
    readonly port: string = UpdatesPort.updates
  ) {}

  list(month: string | undefined, ok: (l: UpdateList) => void, err: (msg: string) => void): void {
    var req = this.client.userReq(this.uri, this.port, new UpdatesReq(this.uri, month));
    this.client.commit(
      req,
      function (resp: AnsonMsg<AnsonResp>) {
        var l = (resp.Body() as UpdatesResp).updates;
        ok(l || { updates: [] });
      },
      {
        onError: function (code: string, resp: AnsonMsg<AnsonResp>) {
          var body = resp && resp.Body ? resp.Body() : undefined;
          err((body && body.msg ? body.msg() : "") || code);
        },
      }
    );
  }
}
