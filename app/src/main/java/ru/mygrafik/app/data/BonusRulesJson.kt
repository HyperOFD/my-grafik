package ru.mygrafik.app.data

import org.json.JSONArray
import org.json.JSONObject
import ru.mygrafik.app.domain.Availability
import ru.mygrafik.app.domain.BonusRules
import ru.mygrafik.app.domain.BonusTier
import ru.mygrafik.app.domain.TierMode

internal fun BonusRules.toJson(): JSONObject = JSONObject()
    .put("reliabilityEligible", reliabilityEligible)
    .put("availability", availability.name)
    .put("normMinutes", normMinutes)
    .put("tierMode", tierMode.name)
    .put("tiers", JSONArray().also { array ->
        tiers.forEach { array.put(JSONObject().put("hours", it.hours).put("kopecks", it.kopecks)) }
    })

internal fun decodeBonusRules(json: JSONObject): BonusRules {
    val array = json.getJSONArray("tiers")
    require(array.length() <= 744) { "Слишком много порогов" }
    val eligible = json.get("reliabilityEligible")
    require(eligible is Boolean) { "Некорректное условие премии надёжности" }
    return BonusRules(eligible, Availability.valueOf(json.getString("availability")),
        json.strictInt("normMinutes"), TierMode.valueOf(json.getString("tierMode")),
        List(array.length()) { index ->
            val tier = array.getJSONObject(index)
            BonusTier(tier.strictInt("hours"), tier.strictLong("kopecks"))
        })
}
