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

    /** Lore of the previous page button of a picker. */
    public var previousHint: String = "Click to go back a page"

    /** Lore of the next page button of a picker. */
    public var nextHint: String = "Click to see the next page"

    /** Lore of the search button of a picker. */
    public var searchHint: String = "Click to search by name"

    /** Lore of the category button of the material picker. */
    public var categoryHint: String = "Click to choose a category"
}
