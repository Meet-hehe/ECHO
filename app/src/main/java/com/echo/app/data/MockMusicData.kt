package com.echo.app.data

object MockMusicData {
    val hindiSongs = listOf(
        MusicTrack("h1", "Kesariya", "Arijit Singh", "Brahmastra"),
        MusicTrack("h2", "Tum Hi Ho", "Arijit Singh", "Aashiqui 2"),
        MusicTrack("h3", "Apna Bana Le", "Arijit Singh", "Bhediya"),
        MusicTrack("h4", "Heeriye", "Jasleen Royal, Arijit Singh", "Heeriye"),
        MusicTrack("h5", "Chaleya", "Anirudh Ravichander, Arijit Singh", "Jawan"),
        MusicTrack("h6", "O Maahi", "Pritam, Arijit Singh", "Dunki")
    )

    val englishSongs = listOf(
        MusicTrack("e1", "Blinding Lights", "The Weeknd", "After Hours"),
        MusicTrack("e2", "Perfect", "Ed Sheeran", "Divide"),
        MusicTrack("e3", "Yellow", "Coldplay", "Parachutes"),
        MusicTrack("e4", "Until I Found You", "Stephen Sanchez", "Easy On My Eyes"),
        MusicTrack("e5", "Sweater Weather", "The Neighbourhood", "I Love You"),
        MusicTrack("e6", "The Night We Met", "Lord Huron", "Strange Trails")
    )

    val sampleAudioUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-1.mp3"

    val allSongs = hindiSongs + englishSongs
}
