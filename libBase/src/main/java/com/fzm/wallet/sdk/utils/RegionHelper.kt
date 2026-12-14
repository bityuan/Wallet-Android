package com.fzm.wallet.sdk.utils

import android.content.Context
import android.telephony.TelephonyManager

object RegionHelper {

    private const val KEY_IS_CHINA = "region_is_china"

    fun isChinaUser(): Boolean {
        //return MMkvUtil.decodeBoolean(KEY_IS_CHINA)
        return false
    }

    suspend fun checkRegion(context: Context) {
        val isSim = checkSim(context)
        MMkvUtil.encode(KEY_IS_CHINA, isSim)
    }

    private fun checkSim(context: Context): Boolean {
        return try {
            val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
                ?: return false
            val simCountry = tm.simCountryIso?.lowercase()
            val networkCountry = tm.networkCountryIso?.lowercase()
            simCountry == "cn" || networkCountry == "cn"
        } catch (e: Exception) {
            false
        }
    }
}
