// first: fetch and AbortController for IE 9 / iOS 6, before semantier is used (semantier 1.1.5+)
import "@anclient/semantier/legacy";
import type { UpdateItem, UpdateList, UpdateLister } from "./updates-tier";
import { defaultTier } from "./default-tier";

/** A card of the page: an item of the update list, Java io.oz.sdoc.htmlsrv.UpdateItem. */
export type ResourceItem = UpdateItem;

export interface ResourceDirectoryOptions {
  /** default: html-service's update list tier, at the page's origin, {@link defaultTier} */
  tier?: UpdateLister;
  chipsId?: string;
  monthsId?: string;
  searchId?: string;
  statusId?: string;
  gridId?: string;
  autoInit?: boolean;
}

export class ResourceDirectory {
  private tier: UpdateLister;
  private allItems: ResourceItem[] = [];
  /** the older months not loaded yet, "yyyy-MM:count" */
  private months: string[] = [];
  private total: number = 0;
  private since: string = "";
  private selectedCategory: string = "All";
  private searchQuery: string = "";

  private chipsEl: HTMLElement | null;
  private searchEl: HTMLInputElement | null;
  private statusEl: HTMLElement | null;
  private gridEl: HTMLElement | null;
  private monthsEl: HTMLElement | null;

  constructor(options: ResourceDirectoryOptions = {}) {
    this.tier = options.tier || defaultTier();

    this.chipsEl = document.getElementById(options.chipsId || "category-chips");
    this.searchEl = document.getElementById(
      options.searchId || "search-input"
    ) as HTMLInputElement | null;
    this.statusEl = document.getElementById(options.statusId || "status");
    this.gridEl = document.getElementById(options.gridId || "resource-grid");
    this.monthsEl = document.getElementById(options.monthsId || "months");

    this.bindEvents();

    if (options.autoInit !== false) {
      this.init();
    }
  }

  public init(): void {
    this.loadFirst();
  }

  public setCategory(category: string): void {
    this.selectedCategory = category;
    this.renderChips();
    this.renderCards();
  }

  public setSearchQuery(query: string): void {
    this.searchQuery = query;
    this.renderCards();
  }

  private escapeHtml(value: unknown): string {
    if (value === null || value === undefined) {
      return "";
    }
    return String(value)
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;")
      .replace(/'/g, "&#39;");
  }

  private trimStr(value: unknown): string {
    return String(value || "").replace(/^\s+|\s+$/g, "");
  }

  private isArray(value: unknown): value is unknown[] {
    return Object.prototype.toString.call(value) === "[object Array]";
  }

  private extractItems(parsed: UpdateList): ResourceItem[] {
    return parsed && this.isArray(parsed.updates) ? parsed.updates : [];
  }

  private getCategories(items: ResourceItem[]): string[] {
    var seen: { [key: string]: boolean } = {};
    var list: string[] = ["All"];
    var i: number;
    var cat: string | undefined;

    for (i = 0; i < items.length; i++) {
      cat = items[i].category;
      if (cat && !seen[cat]) {
        seen[cat] = true;
        list.push(cat);
      }
    }
    return list;
  }

  private renderChips(): void {
    if (!this.chipsEl) {
      return;
    }
    var categories = this.getCategories(this.allItems);
    var html = "";
    var i: number;
    var cat: string;
    var cls: string;

    for (i = 0; i < categories.length; i++) {
      cat = categories[i];
      cls = cat === this.selectedCategory ? "chip active" : "chip";
      html +=
        '<button type="button" class="' +
        cls +
        '" data-category="' +
        this.escapeHtml(cat) +
        '">' +
        this.escapeHtml(cat) +
        "</button>";
    }
    this.chipsEl.innerHTML = html;
  }

  private filterItems(): ResourceItem[] {
    var q = this.trimStr(this.searchQuery).toLowerCase();
    var results: ResourceItem[] = [];
    var i: number;
    var item: ResourceItem;
    var haystack: string;
    var tagsText: string;

    for (i = 0; i < this.allItems.length; i++) {
      item = this.allItems[i];
      if (
        this.selectedCategory !== "All" &&
        item.category !== this.selectedCategory
      ) {
        continue;
      }
      if (q) {
        tagsText =
          item.tags && item.tags.length ? item.tags.join(" ") : "";
        haystack = [
          item.title || "",
          item.summary || "",
          item.category || "",
          tagsText,
        ]
          .join(" ")
          .toLowerCase();

        if (haystack.indexOf(q) === -1) {
          continue;
        }
      }
      results.push(item);
    }
    return results;
  }

  private renderCards(): void {
    if (!this.gridEl) {
      return;
    }

    var filtered = this.filterItems();
    var html = "";
    var i: number;
    var j: number;
    var item: ResourceItem;
    var bannerHtml: string;
    var tagsHtml: string;

    if (this.allItems.length === 0) {
      this.gridEl.innerHTML = "";
      return;
    }

    if (filtered.length === 0) {
      this.gridEl.innerHTML =
        '<div class="status-msg">No matching resources found.</div>';
      return;
    }

    for (i = 0; i < filtered.length; i++) {
      item = filtered[i];

      bannerHtml = '<div class="card-banner">';
      if (item.image) {
        bannerHtml +=
          '<img src="' +
          this.escapeHtml(item.image) +
          '" alt="' +
          this.escapeHtml(item.title || "") +
          '" onerror="this.style.display=\'none\';" />';
      }
      if (item.category) {
        bannerHtml +=
          '<span class="card-badge">' +
          this.escapeHtml(item.category) +
          "</span>";
      }
      bannerHtml += "</div>";

      tagsHtml = "";
      if (item.tags && item.tags.length) {
        tagsHtml += '<div class="tag-list">';
        for (j = 0; j < item.tags.length; j++) {
          tagsHtml +=
            '<span class="tag">#' +
            this.escapeHtml(item.tags[j]) +
            "</span>";
        }
        tagsHtml += "</div>";
      }

      html +=
        '<div class="card-col">' +
        '<a class="card" href="' +
        this.escapeHtml(item.url || "#") +
        '">' +
        bannerHtml +
        '<div class="card-body">' +
        '<div class="card-meta">' +
        '<span class="card-cat">' +
        this.escapeHtml(item.category || "") +
        "</span>" +
        '<span class="card-date">' +
        this.escapeHtml(item.updatedAt || "") +
        "</span>" +
        '<div class="clearfix"></div>' +
        "</div>" +
        '<h2 class="card-title">' +
        this.escapeHtml(item.title || "Untitled") +
        "</h2>" +
        '<p class="card-summary">' +
        this.escapeHtml(item.summary || "") +
        "</p>" +
        tagsHtml +
        "</div>" +
        "</a>" +
        "</div>";
    }

    this.gridEl.innerHTML = html;
  }

  private setStatus(message: string): void {
    if (this.statusEl) {
      this.statusEl.innerHTML = this.escapeHtml(message);
    }
  }

  private applyItems(items: ResourceItem[], message: string): void {
    this.allItems = items;
    this.setStatus(message);
    this.renderChips();
    this.renderCards();
    this.renderMonths();
  }

  private shownMessage(): string {
    if (this.total === 0 && this.allItems.length === 0) {
      return "Nothing published yet.";
    }
    return (
      this.allItems.length + " of " + this.total + " published" +
      (this.since ? ", updated since " + this.since : "") + "."
    );
  }

  /** The first page: the last 30 days, and the older months. */
  public loadFirst(): void {
    var self = this;
    this.tier.list(
      undefined, // last month
      function (parsed) {
        var items = self.extractItems(parsed);
        self.months = self.isArray(parsed.months) ? parsed.months.slice(0) : [];
        self.total = typeof parsed.total === "number" ? parsed.total : items.length;
        self.since = parsed.since || "";
        self.applyItems(items, "");
        self.setStatus(self.shownMessage());
      },
      function (message) {
        self.months = [];
        self.total = 0;
        self.applyItems([], "The list of published pages isn't available. " + message);
      }
    );
  }

  /** Load an older month: its items not shown yet are added. */
  public loadMonth(month: string): void {
    var self = this;
    this.setStatus("Loading " + month + "...");
    this.tier.list(
      month,
      function (parsed) {
        var shown: { [id: string]: boolean } = {};
        var items = self.extractItems(parsed);
        var i: number;
        for (i = 0; i < self.allItems.length; i++) {
          shown[self.allItems[i].id || ""] = true;
        }
        var all = self.allItems.slice(0);
        for (i = 0; i < items.length; i++) {
          if (!items[i].id || !shown[items[i].id as string]) {
            all.push(items[i]);
          }
        }
        var left: string[] = [];
        for (i = 0; i < self.months.length; i++) {
          if (self.months[i].split(":")[0] !== month) {
            left.push(self.months[i]);
          }
        }
        self.months = left;
        self.since = parsed.since || self.since;
        self.applyItems(all, "");
        self.setStatus(self.shownMessage());
      },
      function (message) {
        self.setStatus(message || "The month " + month + " isn't available.");
      }
    );
  }

  private renderMonths(): void {
    if (!this.monthsEl) {
      return;
    }
    var html = "";
    var i: number;
    var mc: string[];
    for (i = 0; i < this.months.length; i++) {
      mc = this.months[i].split(":");
      html +=
        '<button type="button" class="chip" data-month="' +
        this.escapeHtml(mc[0]) +
        '">' +
        this.escapeHtml(mc[0]) +
        (mc.length > 1 ? " (" + this.escapeHtml(mc[1]) + ")" : "") +
        "</button>";
    }
    this.monthsEl.innerHTML = html ? '<span class="months-label">More: </span>' + html : "";
  }

  private bindEvents(): void {
    var self = this;

    if (this.chipsEl) {
      this.chipsEl.onclick = function (e: MouseEvent) {
        var evt = e || (window.event as unknown as MouseEvent);
        var target = (evt ? evt.target : null) as HTMLElement | null;
        var cat = target ? target.getAttribute("data-category") : null;
        if (cat) {
          self.setCategory(cat);
        }
      };
    }

    if (this.monthsEl) {
      this.monthsEl.onclick = function (e: MouseEvent) {
        var evt = e || (window.event as unknown as MouseEvent);
        var target = (evt ? evt.target : null) as HTMLElement | null;
        var month = target ? target.getAttribute("data-month") : null;
        if (month) {
          self.loadMonth(month);
        }
      };
    }

    if (this.searchEl) {
      this.searchEl.onkeyup = function () {
        self.setSearchQuery(self.searchEl ? self.searchEl.value : "");
      };
      this.searchEl.onchange = function () {
        self.setSearchQuery(self.searchEl ? self.searchEl.value : "");
      };
    }
  }
}

// Auto-instantiate when loaded directly in a page with default DOM IDs
if (typeof window !== "undefined") {
  var win = window as unknown as {
    __resourceDirectoryInstance?: ResourceDirectory;
    ResourceDirectory?: typeof ResourceDirectory;
  };
  win.ResourceDirectory = ResourceDirectory;

  var start = function () {
    if (!win.__resourceDirectoryInstance) {
      win.__resourceDirectoryInstance = new ResourceDirectory();
    }
  };

  if (document.readyState === "loading" && document.addEventListener) {
    document.addEventListener("DOMContentLoaded", start, false);
  } else {
    start();
  }
}
