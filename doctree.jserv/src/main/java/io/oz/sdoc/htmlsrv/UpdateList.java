package io.oz.sdoc.htmlsrv;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.TreeMap;

import io.odysz.anson.Anson;
import io.odysz.anson.AnsonField;
import io.oz.sdoc.SDocRef;

/**
 * The published pages' update list, update-portal's index.json (web-dist/update/index.json), e.g.<pre>
 * {"type": "io.oz.sdoc.htmlsrv.UpdateList",
 *  "since":   "2026-11-30",
 *  "months":  ["2026-11:3", "2026-10:7"],
 *  "updates": [{"type": "io.oz.sdoc.htmlsrv.UpdateItem", ...}],
 *  "total":   42,
 *  "writtenAt": "2026-12-30 12:55:00"}</pre>
 *
 * <ul>
 * <li>The first page, {@link #of(Collection, String, LocalDate)} with month null: the pages updated in the
 * last {@link #days} days, since {@link #since}, and the older months with updates, {@link #months}.</li>
 * <li>A month's page: the month's pages, since its first day, without months.</li>
 * </ul>
 * Built of the published pages by the synode (DoctreeReq.A.updateList) and by html-service
 * (ResPathsTier, the first page, of the pages it serves).
 *
 * @since 0.1.8
 */
public class UpdateList extends Anson {
	/** the first page's days */
	public static final int days = 30;

	static final DateTimeFormatter written = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

	/** the oldest day of {@link #updates}, yyyy-MM-dd */
	public String since;

	/**
	 * the first page's older months, newest first: "yyyy-MM:count", counting the pages updated before
	 * {@link #since} only; null for a month's page
	 */
	@AnsonField(valType="java.lang.String")
	public ArrayList<String> months;

	/** newest first */
	@AnsonField(valType="io.oz.sdoc.htmlsrv.UpdateItem")
	public ArrayList<UpdateItem> updates;

	/** all the published pages */
	public int total;

	/** yyyy-MM-dd HH:mm:ss */
	public String writtenAt;

	public UpdateList() {
		updates = new ArrayList<UpdateItem>();
	}

	/**
	 * @param pubs the published pages, with pubpaths
	 * @param month null: the first page; e.g. "2026-10": that month's
	 * @param today the first page's last day
	 * @return the list
	 */
	public static UpdateList of(Collection<SDocRef> pubs, String month, LocalDate today) {
		UpdateList l = new UpdateList();
		l.since = month == null ? today.minusDays(days).toString() : month + "-01";
		l.total = pubs.size();
		l.writtenAt = LocalDateTime.now().format(written);

		// month, count; newest first
		TreeMap<String, Integer> older = new TreeMap<String, Integer>((a, b) -> b.compareTo(a));

		for (SDocRef d : pubs) {
			UpdateItem it = new UpdateItem(d);
			if (month != null) {
				if (it.updatedAt.startsWith(month + "-"))
					l.updates.add(it);
			}
			else if (it.updatedAt.compareTo(l.since) >= 0)
				l.updates.add(it);
			else if (it.updatedAt.length() >= 7)
				older.merge(it.updatedAt.substring(0, 7), 1, Integer::sum);
		}

		l.updates.sort((a, b) -> b.updatedAt.compareTo(a.updatedAt));

		if (month == null) {
			l.months = new ArrayList<String>();
			older.forEach((m, n) -> l.months.add(m + ":" + n));
		}
		return l;
	}
}
