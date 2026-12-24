package com.carbonvpn.app.ui.settings

import com.carbonvpn.app.shared.resources.*
import com.carbonvpn.app.shared.resources.Res
import org.jetbrains.compose.resources.DrawableResource

/** One icon the app can wear. Made by tools/app_icons.py. */
class AppIcon(val id: String, val en: String, val fa: String, val art: DrawableResource)

class AppIconGroup(val id: String, val en: String, val fa: String, val icons: List<AppIcon>)

val AppIconGroups: List<AppIconGroup> = listOf(
    AppIconGroup("carbon", "Carbon", "کربن", listOf(
        AppIcon("auto", "Follows the phone", "هماهنگ با گوشی", Res.drawable.appicon_auto),
        AppIcon("black", "Black", "سیاه", Res.drawable.appicon_black),
        AppIcon("white", "White", "سفید", Res.drawable.appicon_white),
    )),
    AppIconGroup("materials", "3D materials", "سه‌بعدی", listOf(
        AppIcon("gold", "Gold", "طلا", Res.drawable.appicon_gold),
        AppIcon("lava", "Lava", "گدازه", Res.drawable.appicon_lava),
        AppIcon("ice", "Ice", "یخ", Res.drawable.appicon_ice),
        AppIcon("lightning", "Lightning", "صاعقه", Res.drawable.appicon_lightning),
        AppIcon("fiber", "Carbon fibre", "فیبر کربن", Res.drawable.appicon_fiber),
        AppIcon("fur", "Pink fur", "خز صورتی", Res.drawable.appicon_fur),
        AppIcon("balloon", "Foil balloon", "بادکنک فویلی", Res.drawable.appicon_balloon),
        AppIcon("donut", "Donut", "دونات", Res.drawable.appicon_donut),
        AppIcon("honey", "Honey", "عسل", Res.drawable.appicon_honey),
        AppIcon("water", "Water", "آب", Res.drawable.appicon_water),
        AppIcon("amethyst", "Amethyst", "آمتیست", Res.drawable.appicon_amethyst),
        AppIcon("wool", "Knitted", "بافتنی", Res.drawable.appicon_wool),
    )),
    AppIconGroup("memes", "Memes", "میم‌ها", listOf(
        AppIcon("bananacat", "Banana cat", "گربهٔ موزی", Res.drawable.appicon_bananacat),
        AppIcon("hamster", "Sad hamster", "همستر غمگین", Res.drawable.appicon_hamster),
        AppIcon("goose", "Goose with a knife", "غاز چاقوکش", Res.drawable.appicon_goose),
        AppIcon("toastcat", "Toast cat", "گربه‌تست", Res.drawable.appicon_toastcat),
        AppIcon("bonk", "Bonk", "بونک", Res.drawable.appicon_bonk),
        AppIcon("penguin", "Lonely penguin", "پنگوئن تنها", Res.drawable.appicon_penguin),
        AppIcon("shark", "Shark in sneakers", "کوسهٔ کتونی‌پوش", Res.drawable.appicon_shark),
        AppIcon("sideeye", "Side-eye", "نگاه مشکوک", Res.drawable.appicon_sideeye),
        AppIcon("lasercat", "Laser cat", "گربهٔ لیزری", Res.drawable.appicon_lasercat),
        AppIcon("goat", "Screaming goat", "بز جیغ‌زن", Res.drawable.appicon_goat),
        AppIcon("hippo", "Baby hippo", "بچه اسب آبی", Res.drawable.appicon_hippo),
        AppIcon("moai", "Moai", "موآی", Res.drawable.appicon_moai),
        AppIcon("skeleton", "Still waiting", "هنوز منتظرم", Res.drawable.appicon_skeleton),
        AppIcon("unicycle", "Here he comes", "قورباغهٔ تک‌چرخ", Res.drawable.appicon_unicycle),
        AppIcon("melting", "I am fine", "حالم خوبه", Res.drawable.appicon_melting),
        AppIcon("brain", "Big brain", "مغز کهکشانی", Res.drawable.appicon_brain),
        AppIcon("raccoon", "Caught", "مچش رو گرفتیم", Res.drawable.appicon_raccoon),
        AppIcon("seal", "Laughing seal", "فوک خندان", Res.drawable.appicon_seal),
    )),
    AppIconGroup("trends", "Trending", "داغ این روزها", listOf(
        AppIcon("pistachio", "Pistachio chocolate", "شکلات دبی", Res.drawable.appicon_pistachio),
        AppIcon("matcha", "Iced matcha", "ماچا", Res.drawable.appicon_matcha),
        AppIcon("racer", "Race car", "ماشین مسابقه", Res.drawable.appicon_racer),
        AppIcon("coquette", "Pink bow", "پاپیون صورتی", Res.drawable.appicon_coquette),
        AppIcon("butterfly", "Butterfly", "پروانه‌ای", Res.drawable.appicon_butterfly),
        AppIcon("cyber", "Cyberpunk", "سایبرپانک", Res.drawable.appicon_cyber),
    )),
    AppIconGroup("beach", "Sunny crime city", "شهر ساحلی", listOf(
        AppIcon("vice", "Sunset", "غروب ساحل", Res.drawable.appicon_vice),
        AppIcon("drift", "Drift", "دریفت", Res.drawable.appicon_drift),
        AppIcon("flamingo", "Flamingo", "فلامینگو", Res.drawable.appicon_flamingo),
        AppIcon("cash", "Cash", "پول", Res.drawable.appicon_cash),
        AppIcon("gator", "Gator", "تمساح", Res.drawable.appicon_gator),
        AppIcon("palmneon", "Night palm", "نخل نئونی", Res.drawable.appicon_palmneon),
    )),
    AppIconGroup("football", "Football", "فوتبالی", listOf(
        AppIcon("blaugrana", "Blue and garnet", "آبی‌اناری", Res.drawable.appicon_blaugrana),
        AppIcon("royal", "Royal white", "سفید سلطنتی", Res.drawable.appicon_royal),
        AppIcon("reds", "Reds", "قرمزها", Res.drawable.appicon_reds),
        AppIcon("blues", "Blues", "آبی‌ها", Res.drawable.appicon_blues),
        AppIcon("trophy", "Champions", "قهرمان", Res.drawable.appicon_trophy),
        AppIcon("leather", "Football", "توپ فوتبال", Res.drawable.appicon_leather),
    )),
    AppIconGroup("hidden", "In disguise", "پنهان", listOf(
        AppIcon("calculator", "Calculator", "ماشین حساب", Res.drawable.appicon_calculator),
        AppIcon("notes", "Notes", "یادداشت", Res.drawable.appicon_notes),
        AppIcon("clock", "Clock", "ساعت", Res.drawable.appicon_clock),
        AppIcon("weather", "Weather", "آب‌وهوا", Res.drawable.appicon_weather),
        AppIcon("music", "Music", "موسیقی", Res.drawable.appicon_music),
        AppIcon("book", "Dictionary", "لغت‌نامه", Res.drawable.appicon_book),
    )),
)
