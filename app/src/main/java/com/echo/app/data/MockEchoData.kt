package com.echo.app.data

object MockEchoData {
    val dummyEchos = listOf(
        Echo(
            id = "1",
            username = "alex_vibes",
            userHandle = "@alex_vibes",
            mediaUri = "", // Placeholder
            mediaType = EchoMediaType.IMAGE,
            caption = "Late night walks hit different with this track.",
            musicTrackId = "e1",
            musicTitle = "Blinding Lights",
            musicArtist = "The Weeknd",
            locationName = "Central Park, NY",
            latitude = 40.785091,
            longitude = -73.968285,
            createdAt = System.currentTimeMillis() - 7200000 // 2h ago
        ),
        Echo(
            id = "2",
            username = "sarah_j",
            userHandle = "@sarah_j",
            mediaUri = "", // Placeholder
            mediaType = EchoMediaType.IMAGE,
            caption = "The energy here is insane!",
            musicTrackId = "h5",
            musicTitle = "Chaleya",
            musicArtist = "Anirudh Ravichander, Arijit Singh",
            locationName = "Shibuya Crossing",
            latitude = 35.659466,
            longitude = 139.700553,
            createdAt = System.currentTimeMillis() - 86400000 // 1d ago
        ),
        Echo(
            id = "3",
            username = "mike_echo",
            userHandle = "@mike_echo",
            mediaUri = "", // Placeholder
            mediaType = EchoMediaType.IMAGE,
            caption = "Classic view, classic tune.",
            musicTrackId = "e3",
            musicTitle = "Yellow",
            musicArtist = "Coldplay",
            locationName = "Golden Gate Bridge",
            latitude = 37.819928,
            longitude = -122.478255,
            createdAt = System.currentTimeMillis() - 3600000 // 1h ago
        ),
        Echo(
            id = "4",
            username = "lena_music",
            userHandle = "@lena_music",
            mediaUri = "", // Placeholder
            mediaType = EchoMediaType.IMAGE,
            caption = "History and music combined.",
            musicTrackId = "e6",
            musicTitle = "The Night We Met",
            musicArtist = "Lord Huron",
            locationName = "Berlin Wall",
            latitude = 52.507443,
            longitude = 13.390391,
            createdAt = System.currentTimeMillis() - 172800000 // 2d ago
        ),
        Echo(
            id = "5",
            username = "traveler_k",
            userHandle = "@traveler_k",
            mediaUri = "",
            mediaType = EchoMediaType.IMAGE,
            caption = "Found this hidden gem.",
            musicTrackId = "e4",
            musicTitle = "Until I Found You",
            musicArtist = "Stephen Sanchez",
            locationName = "Local Park",
            latitude = 23.0225, // Ahmedabad approx
            longitude = 72.5714,
            createdAt = System.currentTimeMillis() - 1800000 // 30m ago
        ),
        Echo(
            id = "6",
            username = "city_lights",
            userHandle = "@city_lights",
            mediaUri = "",
            mediaType = EchoMediaType.IMAGE,
            caption = "The skyline is glowing tonight.",
            musicTrackId = "e1",
            musicTitle = "Blinding Lights",
            musicArtist = "The Weeknd",
            locationName = "Downtown",
            latitude = 23.0235,
            longitude = 72.5724,
            createdAt = System.currentTimeMillis() - 3600000 // 1h ago
        )
    )
}
