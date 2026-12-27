package com.example.data.remote

import com.squareup.moshi.FromJson
import com.squareup.moshi.Json
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import com.squareup.moshi.ToJson

data class StalkResponse(
    val ok: Boolean = false,
    val cached: Boolean = false,
    val version: String? = null,
    val ms: Long? = null,
    val error: String? = null,
    val message: String? = null,
    val profile: PlayerProfile? = null,
    val collector: CollectorInfo? = null,
    val affinity: AffinityInfo? = null,
    val koleksi: KoleksiBreakdown? = null,
    val skins: List<SkinItem> = emptyList(),
    @Json(name = "skins_summary") val skinsSummary: SkinsSummary? = null,
)

data class AffinityInfo(
    val total: Int = 0,
    val status: String? = null,
    @Json(name = "is_hidden") val isHidden: Boolean = false,
    val showcase: AffinityShowcase? = null,
    val partners: List<AffinityPartner> = emptyList(),
)

data class AffinityShowcase(
    val relationship: String? = null,
    val level: String? = null,
    @Json(name = "raw_level") val rawLevel: Int = 0,
)

data class AffinityPartner(
    val uid: String? = null,
    val server: String? = null,
    val nickname: String? = null,
    val relationship: String? = null,
    @Json(name = "intimacy_score") val intimacyScore: Int = 0,
    val display: String? = null,
)

data class CollectorInfo(
    val name: String? = null,
    val level: Int = 0,
    val points: Int = 0,
)

data class KoleksiBreakdown(
    val legend: Int = 0,
    val grand: Int = 0,
    val exquisite: Int = 0,
    val deluxe: Int = 0,
    val exceptional: Int = 0,
    val common: Int = 0,
    @Json(name = "painted_skin") val paintedSkin: Int = 0,
    @Json(name = "skin_resplendent") val skinResplendent: Int = 0,
)

data class PlayerProfile(
    val id: Long = 0L,
    val zone: Long = 0L,
    val nickname: String = "Tanpa Nama",
    val level: Int = 0,
    val region: String? = null,
    @Json(name = "region_code") val regionCode: String? = null,
    val avatar: String? = null,
    @Json(name = "avatar_source") val avatarSource: String? = null,
    val bio: String? = null,
    val gender: String? = null,
    val lane: String? = null,
    val title: String? = null,
    val location: String? = null,
    val rank: String? = null,
    @Json(name = "rank_tier") val rankTier: String? = null,
    val stars: Int = 0,
    @Json(name = "rank_points") val rankPoints: Int = 0,
    @Json(name = "highest_rank") val highestRank: String? = null,
    @Json(name = "highest_stars") val highestStars: Int = 0,
    val heroes: Int = 0,
    @Json(name = "skins_total") val skinsTotal: Int = 0,
    @Json(name = "creation_timestamp") val creationTimestamp: Long? = null,
    @Json(name = "created_date") val createdDate: String? = null,
    @Json(name = "account_age") val accountAge: String? = null,
    @Json(name = "total_active_days") val totalActiveDays: Int = 0,
    @Json(name = "affinity_total") val affinityTotal: Int = 0,
    @Json(name = "affinity_status") val affinityStatus: String? = null,
    val matches: Int = 0,
    val likes: Int = 0,
    @Json(name = "battle_likes") val battleLikes: Int = 0,
    val followers: Int = 0,
    val following: Int = 0,
    val verified: Boolean = false,
    val live: Boolean = false,
    val squad: String? = null,
    val season: String? = null,
    @Json(name = "season_ranked") val seasonRanked: String? = null,
    @Json(name = "took_ms") val tookMs: Long? = null,
)

data class SkinItem(
    val hero: String = "",
    val name: String = "",
    val tier: String = "Standard",
    val series: String = "Lainnya",
    val group: String = "",
    val premium: Boolean = false,
    val code: String = "",
    val painted: Boolean = false,
    val img: String? = null,
    val obtained: Long? = null,
)

data class SkinsSummary(
    val total: Int = 0,
    val premium: Int = 0,
    val painted: Int = 0,
    val untagged: Int = 0,
    @Json(name = "by_tier") val byTier: Map<String, Int> = emptyMap(),
    @Json(name = "by_series") val bySeries: List<SeriesEntry> = emptyList(),
)

data class SeriesEntry(
    val name: String,
    val count: Int,
)

class SeriesEntryAdapter {
    @FromJson
    fun fromJson(reader: JsonReader): SeriesEntry {
        var name = "Lainnya"
        var count = 0
        when (reader.peek()) {
            JsonReader.Token.BEGIN_ARRAY -> {
                reader.beginArray()
                if (reader.hasNext()) {
                    name = when (reader.peek()) {
                        JsonReader.Token.STRING -> reader.nextString()
                        else -> {
                            reader.skipValue()
                            "Lainnya"
                        }
                    }
                }
                if (reader.hasNext()) {
                    count = when (reader.peek()) {
                        JsonReader.Token.NUMBER -> reader.nextInt()
                        JsonReader.Token.STRING -> reader.nextString().toIntOrNull() ?: 0
                        else -> {
                            reader.skipValue()
                            0
                        }
                    }
                }
                while (reader.hasNext()) {
                    reader.skipValue()
                }
                reader.endArray()
            }
            JsonReader.Token.BEGIN_OBJECT -> {
                reader.beginObject()
                while (reader.hasNext()) {
                    when (reader.nextName()) {
                        "name", "series" -> name = reader.nextString()
                        "count", "total" -> count = reader.nextInt()
                        else -> reader.skipValue()
                    }
                }
                reader.endObject()
            }
            else -> reader.skipValue()
        }
        return SeriesEntry(name = name, count = count)
    }

    @ToJson
    fun toJson(writer: JsonWriter, value: SeriesEntry) {
        writer.beginArray()
        writer.value(value.name)
        writer.value(value.count)
        writer.endArray()
    }
}
