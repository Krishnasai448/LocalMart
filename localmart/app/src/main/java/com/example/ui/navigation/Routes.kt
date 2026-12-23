package com.example.ui.navigation

object Routes {
    const val HOME = "home"
    const val CATEGORIES = "categories"
    const val SELL = "sell"
    const val SELL_EDIT = "sell?listingId={listingId}"
    const val CHATS = "chats"
    const val PROFILE = "profile"

    const val SEARCH = "search?categoryId={categoryId}&subcategoryId={subcategoryId}"
    const val LISTING_DETAIL = "listing/{listingId}"
    const val CHAT_THREAD = "chat/{conversationId}?otherName={otherName}&otherUserId={otherUserId}&listingTitle={listingTitle}"
    const val AUTH = "auth"
    const val MY_LISTINGS = "my_listings"
    const val FAVOURITES = "favourites"
    const val NOTIFICATIONS = "notifications"
    const val EDIT_PROFILE = "edit_profile"
    const val SETTINGS = "settings"

    fun sellEdit(listingId: String) = "sell?listingId=${encode(listingId)}"
    fun search(categoryId: String? = null, subcategoryId: String? = null) =
        "search?categoryId=${encode(categoryId.orEmpty())}&subcategoryId=${encode(subcategoryId.orEmpty())}"
    fun listingDetail(listingId: String) = "listing/${encode(listingId)}"
    fun chatThread(conversationId: String, otherName: String, otherUserId: String, listingTitle: String?) =
        "chat/${encode(conversationId)}?otherName=${encode(otherName)}&otherUserId=${encode(otherUserId)}&listingTitle=${encode(listingTitle.orEmpty())}"

    private fun encode(value: String): String = java.net.URLEncoder.encode(value, "UTF-8")
}
