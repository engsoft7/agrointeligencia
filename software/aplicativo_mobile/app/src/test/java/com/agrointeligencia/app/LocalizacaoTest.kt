package com.agrointeligencia.app

import android.Manifest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A leitura única (Tempo e município mais próximo) pede o menor alcance que atende. */
class LocalizacaoTest {

    @Test
    fun do_android_12_em_diante_pede_so_a_aproximada() {
        for (sdk in 31..37) {
            assertArrayEquals("API $sdk", arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), permissoesDaLeituraUnica(sdk))
        }
    }

    @Test
    fun ate_o_android_11_o_gps_ainda_exige_a_precisa() {
        for (sdk in 26..30) {
            val pedidas = permissoesDaLeituraUnica(sdk)
            assertTrue("API $sdk", Manifest.permission.ACCESS_FINE_LOCATION in pedidas)
            assertTrue("API $sdk", Manifest.permission.ACCESS_COARSE_LOCATION in pedidas)
        }
    }
}
