package com.taskflow.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.FamilyRestroom
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Work
import androidx.compose.ui.graphics.vector.ImageVector

object CategoryIcons {
    val all: List<Pair<String, ImageVector>> = listOf(
        "work" to Icons.Rounded.Work,
        "person" to Icons.Rounded.Person,
        "wallet" to Icons.Rounded.AccountBalanceWallet,
        "family" to Icons.Rounded.FamilyRestroom,
        "health" to Icons.Rounded.MonitorHeart,
        "shopping" to Icons.Rounded.ShoppingBag,
        "school" to Icons.Rounded.School,
        "category" to Icons.Rounded.Category,
        "home" to Icons.Rounded.Home,
        "flight" to Icons.Rounded.Flight,
        "fitness" to Icons.Rounded.FitnessCenter,
        "food" to Icons.Rounded.Restaurant,
        "pets" to Icons.Rounded.Pets,
        "code" to Icons.Rounded.Code,
        "brush" to Icons.Rounded.Brush,
        "music" to Icons.Rounded.MusicNote,
        "games" to Icons.Rounded.SportsEsports,
        "savings" to Icons.Rounded.Savings,
        "build" to Icons.Rounded.Build,
        "idea" to Icons.Rounded.Lightbulb,
        "star" to Icons.Rounded.Star,
        "book" to Icons.Rounded.MenuBook,
        "event" to Icons.Rounded.Event,
        "groups" to Icons.Rounded.Groups,
        "car" to Icons.Rounded.DirectionsCar,
        "spa" to Icons.Rounded.Spa,
        "coffee" to Icons.Rounded.LocalCafe,
        "palette" to Icons.Rounded.Palette,
    )
    private val map = all.toMap()
    fun get(key: String?): ImageVector = map[key] ?: Icons.Rounded.Category
}
