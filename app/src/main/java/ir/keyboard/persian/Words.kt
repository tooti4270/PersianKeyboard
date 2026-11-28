package ir.keyboard.persian

/** Starter word lists for glide typing (matched by key-path similarity). */
object Words {

    val FA: List<String> = listOf(
        "سلام", "خداحافظ", "ممنون", "مرسی", "لطفا", "بله", "نه", "خوب", "بد", "باشه",
        "من", "تو", "او", "ما", "شما", "آنها", "این", "آن", "چی", "چه",
        "کی", "کجا", "چرا", "چطور", "چقدر", "وقت", "روز", "شب", "امروز", "فردا",
        "دیروز", "حالا", "بعد", "قبل", "همیشه", "هیچ", "خیلی", "کم", "زیاد", "فقط",
        "هم", "را", "به", "از", "در", "با", "برای", "تا", "که", "اگر",
        "اما", "چون", "وقتی", "هست", "است", "نیست", "بود", "شد", "می", "نمی",
        "دارم", "داری", "دارد", "داریم", "دارید", "دارند", "میخوام", "میخوای", "میخواد", "باید",
        "شاید", "میتونم", "میتونی", "میتونه", "برم", "بیام", "بگم", "ببینم", "بدونم", "بکنم",
        "کار", "خانه", "مدرسه", "دانشگاه", "بازار", "شهر", "کشور", "مردم", "دوست", "خانواده",
        "پدر", "مادر", "برادر", "خواهر", "بچه", "مرد", "زن", "دختر", "پسر", "آقا",
        "خانم", "آب", "نان", "غذا", "چای", "قهوه", "کتاب", "فیلم", "موسیقی", "بازی",
        "پول", "قیمت", "گران", "ارزان", "ماشین", "تلفن", "موبایل", "اینترنت", "سایت", "عکس",
        "خبر", "حرف", "صحبت", "سوال", "جواب", "مشکل", "راه", "دست", "سر", "چشم",
        "قلب", "زندگی", "مرگ", "عشق", "دوستی", "خوشحال", "ناراحت", "عصبانی", "خسته", "گرسنه",
        "بزرگ", "کوچک", "جدید", "قدیمی", "سریع", "آرام", "سخت", "آسان", "مهم", "درست",
        "اشتباه", "ممکن", "لازم", "آماده", "شروع", "تمام", "اول", "آخر", "دوم", "سوم",
        "یک", "دو", "سه", "چهار", "پنج", "شش", "هفت", "هشت", "نه", "ده",
        "صبح", "ظهر", "عصر", "هفته", "ماه", "سال", "ساعت", "دقیقه", "لحظه", "زمان",
        "بیا", "برو", "بگو", "ببین", "بشنو", "بخور", "بنوش", "بخواب", "بشین", "وایسا",
        "مراقب", "مواظب", "یاد", "فراموش", "فکر", "میدونم", "نمیدونم", "میفهمم", "دوستت", "عاشق",
        "تبریک", "موفق", "شانس", "امیدوارم", "انشالله", "ماشالله", "خدایا", "وای", "آهان", "خب",
        "دیگه", "هنوز", "الان", "اینجا", "اونجا", "کجاست", "چیست", "کیست", "چگونه", "چند",
        "هر", "همه", "هیچکس", "کسی", "چیزی", "جایی", "طوری", "رنگی", "اندازه", "شکل",
        "صدا", "نور", "هوا", "باران", "برف", "خورشید", "ماه", "ستاره", "آسمان", "زمین",
        "دریا", "کوه", "جنگل", "گل", "درخت", "حیوان", "سگ", "گربه", "پرنده", "ماهی",
    )

    val EN: List<String> = listOf(
        "the", "be", "to", "of", "and", "a", "in", "that", "it", "was",
        "for", "on", "are", "with", "his", "they", "at", "one", "have", "this",
        "from", "by", "hot", "word", "but", "what", "some", "is", "you", "or",
        "had", "her", "she", "each", "which", "their", "time", "will", "way", "about",
        "many", "then", "them", "write", "would", "like", "so", "these", "long", "make",
        "thing", "see", "him", "two", "more", "day", "could", "come", "did", "number",
        "sound", "no", "most", "people", "my", "over", "know", "water", "than", "call",
        "first", "who", "may", "down", "side", "been", "now", "find", "any", "new",
        "work", "part", "take", "get", "place", "made", "live", "where", "after", "back",
        "little", "only", "round", "man", "year", "came", "show", "every", "good", "me",
        "give", "our", "under", "name", "very", "through", "just", "form", "sentence", "great",
        "think", "say", "help", "low", "line", "differ", "turn", "cause", "much", "mean",
        "before", "move", "right", "boy", "old", "too", "same", "tell", "does", "set",
        "three", "want", "air", "well", "also", "play", "small", "end", "put", "home",
        "read", "hand", "port", "large", "spell", "add", "even", "land", "here", "must",
        "big", "high", "such", "follow", "act", "why", "ask", "men", "change", "went",
        "light", "kind", "off", "need", "house", "picture", "try", "us", "again", "animal",
        "point", "mother", "world", "near", "build", "self", "earth", "father", "hello", "thanks",
        "please", "yes", "okay", "love", "happy", "good", "morning", "night", "today", "tomorrow",
        "yesterday", "week", "month", "money", "phone", "computer", "book", "school", "friend", "family",
        "water", "food", "music", "movie", "game", "car", "city", "country", "language", "question",
        "answer", "problem", "idea", "story", "news", "photo", "video", "message", "call", "text",
    )
}
