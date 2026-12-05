package ru.mygrafik.app.data

import org.json.JSONObject
import ru.mygrafik.app.domain.Availability
import ru.mygrafik.app.domain.BonusRules

internal fun BonusRules.toJson(): JSONObject = JSONObject()
    .put("reliabilityEligible", reliabilityEligible)
    .put("availability", availability.name)
    .put("normMinutes", normMinutes)

internal fun decodeBonusRules(json: JSONObject): BonusRules {
    val eligible = json.get("reliabilityEligible")
    require(eligible is Boolean) { "Некорректное условие премии надёжности" }
    return BonusRules(eligible, Availability.valueOf(json.getString("availability")), json.strictInt("normMinutes"))
}
