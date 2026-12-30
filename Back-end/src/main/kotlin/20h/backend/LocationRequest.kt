import kotlinx.serialization.Serializable


@Serializable
data class LocationRequest(
    val latitude: Double,
    val longitude: Double,
    val errorRadius: Int? = null
)
