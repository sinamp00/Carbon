package com.carbonvpn.app.core

import android.content.Context

object IranBypass {
    private val KNOWN_PACKAGES: Set<String> = setOf(
        // Rideshare & delivery
        "cab.snapp.passenger",
        "cab.snapp.driver",
        "cab.snapp.snappbox",
        "com.snapp.box",
        "com.snappfood.passenger",
        "taxi.tap30.passenger",
        "taxi.tap30.driver",
        "com.tapsi.driver",
        "com.alopeyk.customer",
        "com.alopeyk.driver",
        "com.miare.customer",
        "com.miare.driver",
        // E-commerce, travel & classifieds
        "com.digikala",
        "com.digikala.jet",
        "com.digistyle",
        "com.digipay.app",
        "com.mydigipay.app.android",
        "com.sheypoor.mobile",
        "com.basalam.app",
        "com.torob.app",
        "com.technolife.app",
        "com.banimode.android",
        "com.alibaba.ir",
        "com.snapptrip.app",
        "com.jabama.app",
        "com.okala.app",
        "com.fidibo.app",
        "com.taaghche.app",
        "com.ketabrah.app",
        // App stores
        "com.farsitel.bazaar",
        "com.myket.store",
        "com.sibapp.android",
        // Banks, payments & exchanges (non-ir. packages)
        "com.samanpr.blu",
        "com.pmb.mobile",
        "com.bmi.bam",
        "com.bpm.app",
        "com.tosan.tamin",
        "com.tosan.saderat",
        "com.tosan.sepah",
        "com.tosan.parsian",
        "com.tosan.tejarat",
        "com.tosan.keshavarzi",
        "com.tosan.refah",
        "com.tosan.ayandeh",
        "com.tosan.maskan",
        "com.tosan.sina",
        "com.tosan.dey",
        "com.tosan.enbank",
        "com.tosan.karafarin",
        "com.tosan.postbank",
        "com.tosan.tourism",
        "com.sep.sesoot",
        "com.asanpardakht.android",
        "com.asanpardakht.app",
        "com.pec.top",
        "com.sadad.iva",
        "com.shaparak.seke",
        "com.fanap.pod",
        "com.faraboom.wepod",
        "com.zarinpal.android",
        "com.nobitex.app",
        "com.wallex.app",
        "com.bitpin.app",
        "com.ramzinex.app",
        // Health
        "com.paziresh24.android",
        "com.snappdoctor.app",
        "com.drdr.app",
        "com.doctoreto.app",
        // Messengers & education
        "app.rbmain.a",
        "com.rubika.android",
        "net.iGap",
        "org.soroush",
        "com.gap.messenger",
        "com.medu.shad",
        // Media, maps & telecom
        "com.aparat.app",
        "com.aparat.filimo",
        "com.sabaidea.aparat",
        "com.filimo.app",
        "com.namava.app",
        "com.telewebion",
        "com.filmnet.app",
        "com.gapfilm.app",
        "com.neshan.navigator",
        "com.balad.app",
        "com.mtnirancell.myirancell",
        "com.myirancell",
        "com.mci.ecareapp",
        "com.rightel.myrightel",
        "com.shatel.myshatel",
        "com.asiatech.app",
        "com.tci.my",
        "com.mokhaberat.app",
    )

    fun isIranianPackage(packageName: String): Boolean =
        packageName.startsWith("ir.") || packageName in KNOWN_PACKAGES

    fun installedPackages(context: Context, excludeSelf: String = context.packageName): Set<String> =
        runCatching {
            context.packageManager.getInstalledApplications(0)
                .mapNotNullTo(HashSet()) { info ->
                    val pkg = info.packageName ?: return@mapNotNullTo null
                    if (pkg == excludeSelf) null
                    else if (isIranianPackage(pkg)) pkg
                    else null
                }
        }.getOrDefault(emptySet())
}
