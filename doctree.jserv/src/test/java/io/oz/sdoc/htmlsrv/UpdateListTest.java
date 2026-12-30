package io.oz.sdoc.htmlsrv;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.LocalDate;
import java.util.ArrayList;

import org.junit.jupiter.api.Test;

import io.odysz.anson.Anson;
import io.oz.sdoc.SDocRef;

class UpdateListTest {

	static final LocalDate today = LocalDate.of(2026, 12, 30);

	static SDocRef doc(String id, String builtAt, String committedAt) {
		SDocRef d = new SDocRef(id, "t-" + id, "ody");
		d.pubpath = "pub/" + id;
		d.builtAt = builtAt;
		d.committedAt = committedAt;
		return d;
	}

	static SDocRef story(String id, String committedAt, String cover) {
		SDocRef d = doc(id, null, committedAt);
		d.mime = SDocRef.Kind.story;
		d.cover = cover;
		return d;
	}

	static ArrayList<SDocRef> pubs() {
		ArrayList<SDocRef> l = new ArrayList<SDocRef>();
		l.add(doc("d1", "2026-12-28 17:32:00", null));
		l.add(doc("d2", "2026-11-30 00:00:00", null));    // the first page's first day
		l.add(doc("d3", "2026-11-29 23:59:59", null));    // before it: November, older
		l.add(story("s1", "2026-11-03 08:00:00", "h1,0000A3"));
		l.add(doc("d4", "2026-10-01 00:00:00", null));
		l.add(doc("d5", null, null));                     // no date known: counted in total only
		return l;
	}

	@Test
	void testFirstPage() {
		UpdateList l = UpdateList.of(pubs(), null, today);

		assertEquals("2026-11-30", l.since);
		assertEquals(6, l.total);
		assertEquals("d1,d2", ids(l));
		assertEquals("[2026-11:2, 2026-10:1]", l.months.toString());
	}

	@Test
	void testMonth() {
		UpdateList l = UpdateList.of(pubs(), "2026-11", today);

		assertEquals("2026-11-01", l.since);
		assertEquals("d2,d3,s1", ids(l));
		assertNull(l.months);

		UpdateItem s = l.updates.get(2);
		assertEquals(UpdateItem.story, s.category);
		assertEquals("/pub/s1/", s.url);
		assertEquals("/pub/s1/m/h1%2C0000A3", s.image);
		assertEquals("2026-11-03 08:00:00", s.updatedAt);
	}

	@Test
	void testEnvelope() throws Exception {
		UpdateList l = (UpdateList) Anson.fromJson("{\"type\": \"io.oz.sdoc.htmlsrv.UpdateList\", \"updates\": []}");
		assertEquals(0, l.updates.size());
		assertNull(l.months);

		l = (UpdateList) Anson.fromJson(UpdateList.of(pubs(), null, today).toBlock());
		assertEquals("d1,d2", ids(l));
		assertEquals("[2026-11:2, 2026-10:1]", l.months.toString());
	}

	static String ids(UpdateList l) {
		ArrayList<String> ids = new ArrayList<String>();
		for (UpdateItem it : l.updates)
			ids.add(it.id);
		return String.join(",", ids);
	}
}
