package com.apexform.app.data

/** A ready-made plan a user can start from. Every template is a normal, editable plan afterwards. */
data class PlanTemplate(val key: String, val title: String, val summary: String, val spec: PlanSpec)

object PlanTemplates {

    val luka = PlanTemplate(
        key = DefaultPlan.KEY,
        title = "Luka's Push/Pull",
        summary = "4 days · push Mon + Thu, pull Tue + Fri · bars and light dumbbells",
        spec = DefaultPlan.spec,
    )

    val all: List<PlanTemplate> = listOf(luka)

    fun byKey(key: String?): PlanTemplate? = all.firstOrNull { it.key == key }
}
