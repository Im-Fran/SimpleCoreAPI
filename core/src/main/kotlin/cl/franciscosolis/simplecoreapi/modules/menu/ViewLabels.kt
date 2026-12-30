package cl.franciscosolis.simplecoreapi.modules.menu

/** The texts of the ready made views. They are shown as they are. */
// Named arguments with defaults: callers only pass the texts they change.
@Suppress("LongParameterList")
public class ViewLabels(
    public val yes: String = "Yes",
    public val no: String = "No",
    public val confirm: String = "Confirm",
    public val search: String = "Search",
    public val previous: String = "Previous page",
    public val next: String = "Next page",
    public val years: String = "Years",
    public val months: String = "Months",
    public val days: String = "Days",
    public val hours: String = "Hours",
    public val minutes: String = "Minutes",
    public val seconds: String = "Seconds",
    public val ticks: String = "Ticks",
    public val hint: String = "Shift-click: 10 at once",
    public val minimum: String = "Minimum",
) {
    // Properties and not constructor parameters, which would break plugins compiled before them.

    /** Lore of the previous page button of a picker, one line each. */
    public var previousHint: List<String> = listOf(
        "Click: 1 page back", "Right click: 5 pages back", "Shift + right click: 10 pages back", "Q: first page",
    )

    /** Lore of the next page button of a picker, one line each. */
    public var nextHint: List<String> = listOf(
        "Click: 1 page on", "Right click: 5 pages on", "Shift + right click: 10 pages on", "Q: last page",
    )

    /** Lore of the search button of a picker, one line each. */
    public var searchHint: List<String> = listOf("Click: search by name", "Q: clear the search")

    /** Lore of the category button of the material picker, one line each. */
    public var categoryHint: List<String> = listOf("Click to choose a category")

    /** The page a picker is on, at the right of its title. */
    public var pages: (page: Int, count: Int) -> String = { page, count -> "$page of $count pages" }
}
