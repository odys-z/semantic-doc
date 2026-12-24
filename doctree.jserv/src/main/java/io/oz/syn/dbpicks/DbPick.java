package io.oz.syn.dbpicks;

import io.odysz.anson.Anson;

/**
 * A column of the current tables, picked from an earlier version's db by an upgrade, e.g.
 * {@link io.oz.sdoc.DoctreeDBUpgrade}; an item of {@link DbPicks#picks}.
 *
 * <p>Its value is the old table's column of the first of {@link #names} found; if none is found,
 * i.e. the column is new, {@link #dflt} where {@link #when} holds, else the DDL's default.
 * A column without a pick is picked by its own name.</p>
 *
 * @since doctree.jserv 0.1.4
 * @author ody
 */
public class DbPick extends Anson {
	/**
	 * "DB-PICKING-&lt;package version&gt; &lt;table&gt;.&lt;column&gt;", also in a comment of the source line that needs this pick,
	 * e.g. the meta's DDL column; see {@link DbPicks}.
	 */
	public String mark;

	public String tabl;
	public String col;

	/** the names the column ever had in earlier versions, the newest first; null: its own name */
	public String[] names;

	/** default of a new column, a string constant; null: the DDL's */
	public String dflt;

	/**
	 * the condition on the old table's row for {@link #dflt}, e.g. builtAt is not null,
	 * { "op": "isNotnull", "l": "builtAt" }; null: every row. Rows not matching take null.
	 */
	public DbLogic when;

	/** {@link #conv}: an absolute path in the volume into a uri, /vol/ody/a.zip -&gt; $VOLUME_HOME/ody/a.zip */
	public static final String volumeUri = "volume-uri";

	/**
	 * How the picked values are converted while copied; null: not converted. {@link #volumeUri}: by
	 * EnvPath.encodeUri() (semantic.transact), a path not in the volume is kept. A db with such values is
	 * copied even if its columns are the same, see io.oz.sdoc.DoctreeDBUpgrade.
	 *
	 * @since doctree.jserv 0.1.8, Portfolio 0.8.5
	 */
	public String conv;

	public DbPick() { }
}
