package lol.bestai.rjnish.data

/** Stable local categories. Persist enum names, never their ordinal. */
enum class ChatTopic(val label: String, keywords: String) {
    Analytics("Analytics", "analysis|analytics|usage|statistics|stats|metrics|quota|charts?|graphs?|insights"),
    Reading("Reading", "books?|osho|reading|chapters?|episodes?|philosophy|meditation|library|lectures?"),
    Type("Typography", "typography|fonts?|lettering|typeface|headlines?|text effect"),
    Saved("Saved", "pinterest|pins?|bookmarks?|saved|moodboards?"),
    News("News", "news|feed|digest|timeline|posts?|tweets?|updates|briefing"),
    Code("Code", "app|android|development|code|coding|debug|build|gradle|git|api|linux|linux|python|kotlin|flutter|codex|cli|server"),
    Image("Image", "photos?|images?|pictures?|artwork|wallpapers?|posters?|design|illustration|drawing|camera"),
    Video("Video", "videos?|movies?|films?|reels?|tiktok|youtube|animation|footage"),
    Audio("Audio", "songs?|music|audio|spotify|playlist|podcasts?|voice"),
    Travel("Travel", "travel|maps?|trip|flights?|hotels?|places?|directions|itinerary"),
    Tasks("Tasks", "reminders?|calendar|tasks?|todo|schedule|plan|planning|appointments?|routines?"),
    Writing("Writing", "writing|write|notes?|essay|letters?|captions?|draft|poem|quotes?|translate|email"),
    Files("Files", "pdf|files?|documents?|downloads?|folders?|attachments?|spreadsheet"),
    Money("Money", "money|finance|budget|spending|cost|price|receipts?|expenses?|payments?"),
    Food("Food", "food|cooking|meals?|dinner|lunch|restaurants?|recipes?|coffee"),
    Chat("Chat", "");

    private val pattern = Regex("\\b(?:$keywords)\\b", RegexOption.IGNORE_CASE)

    companion object {
        fun detect(title: String, source: String = "", project: String = ""): ChatTopic {
            for (text in listOf(title, source)) {
                if (text.isBlank()) continue
                entries.firstOrNull { it != Chat && it.pattern.containsMatchIn(text) }?.let { return it }
            }
            return if (project.isNotBlank()) Code else Chat
        }
    }
}
