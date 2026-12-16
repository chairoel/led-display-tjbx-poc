package com.tije.led.poc.domain.model

import com.mascill.bx.access.TextColor

/**
 * Sample preset untuk mengisi form dengan data contoh real dari bus Transjakarta.
 * Sumber: docs/referensi/decompile-result/08-sample-data.md
 */
data class SamplePreset(
    val name: String,
    val description: String,
    // Indoor ($000)
    val indoorDynamic: String,
    val indoorDynamicColor: TextColor = TextColor.YELLOW,
    val indoorStatic: String = "",
    val indoorStaticColor: TextColor = TextColor.YELLOW,
    // Side ($100)
    val sideStatic: String = "",
    val sideStaticColor: TextColor = TextColor.YELLOW,
    val sideDynamic: String = "",
    val sideDynamicColor: TextColor = TextColor.YELLOW,
    // Front/Rear ($200)
    val frontStatic: String = "",
    val frontStaticColor: TextColor = TextColor.YELLOW,
    val frontDynamic: String = "",
    val frontDynamicColor: TextColor = TextColor.YELLOW,
)

/**
 * Collection of sample data presets based on real Transjakarta bus scenarios.
 * Source: docs/referensi/decompile-result/08-sample-data.md
 */
object SampleDataPresets {

    /**
     * Skenario: Bus rute 1K mendekati halte Blok M
     * Source: docs/referensi/decompile-result/08-sample-data.md — Skenario utama
     * Raw: $000~Menuju Blok M%$100~1K|~Cibubur - Blok M%$200~1K|~Cibubur - Blok M%
     */
    val rute1kBlokM = SamplePreset(
        name = "Rute 1K — Blok M",
        description = "Bus rute 1K (Cibubur - Blok M), mendekati halte Blok M",
        indoorDynamic = "Menuju Blok M",
        sideStatic = "1K|",
        sideDynamic = "Cibubur - Blok M",
        frontStatic = "1K|",
        frontDynamic = "Cibubur - Blok M",
    )

    /**
     * Skenario A: Rute PIK (1A), mendekati Shelter NICE
     * Raw: $000~Menuju NICE%$100~1A|~PIK 2 - PIK Avenue via Nice%$200~1A|~PIK 2 - PIK Avenue via Nice%
     */
    val rute1aPik = SamplePreset(
        name = "Rute 1A — PIK NICE",
        description = "Bus rute 1A (PIK 2 - PIK Avenue), mendekati shelter NICE",
        indoorDynamic = "Menuju NICE",
        sideStatic = "1A|",
        sideDynamic = "PIK 2 - PIK Avenue via Nice",
        frontStatic = "1A|",
        frontDynamic = "PIK 2 - PIK Avenue via Nice",
    )

    /**
     * Skenario C: Menuju Depo (non-rute)
     * Raw: $000~Menuju Depo%$100~TJ|~Menuju Depo%
     */
    val menujuDepo = SamplePreset(
        name = "Menuju Depo",
        description = "Status non-rute, bus menuju depo",
        indoorDynamic = "Menuju Depo",
        sideStatic = "TJ|",
        sideDynamic = "Menuju Depo",
    )

    /**
     * Skenario E: Persiapan Layanan
     * Raw: $000~Persiapan Layanan%$100~TJ|~Persiapan Layanan%
     */
    val persiapanLayanan = SamplePreset(
        name = "Persiapan Layanan",
        description = "Persiapan sebelum beroperasi",
        indoorDynamic = "Persiapan Layanan",
        sideStatic = "TJ|",
        sideDynamic = "Persiapan Layanan",
    )

    /**
     * Skenario D: Rute panjang Bekasi - Blok M (B13)
     * Raw: $000~Menuju Halte Cipinang%$100~B13|~Bekasi Barat - Blok M%$200~B13|~Bekasi Barat - Blok M%
     */
    val ruteB13Bekasi = SamplePreset(
        name = "Rute B13 — Cipinang",
        description = "Bus rute B13 (Bekasi Barat - Blok M), mendekati halte Cipinang",
        indoorDynamic = "Menuju Halte Cipinang",
        sideStatic = "B13|",
        sideDynamic = "Bekasi Barat - Blok M",
        frontStatic = "B13|",
        frontDynamic = "Bekasi Barat - Blok M",
    )

    /**
     * Skenario B: Pesan darurat dengan warna merah
     * Raw: $000{PERHATIAN!}Menuju Halte Berikutnya%$100~1K|{DARURAT%
     */
    val pesanDarurat = SamplePreset(
        name = "⚠️ DARURAT",
        description = "Pesan darurat dengan warna merah",
        indoorStatic = "PERHATIAN!",
        indoorStaticColor = TextColor.RED,
        indoorDynamic = "Menuju Halte Berikutnya",
        indoorDynamicColor = TextColor.GREEN,
        sideStatic = "1K|",
        sideStaticColor = TextColor.YELLOW,
        sideDynamic = "DARURAT",
        sideDynamicColor = TextColor.RED,
    )

    /**
     * Selamat Datang (dari button SLMT DATANG di AUTORUN)
     * Source: docs/referensi/decompile-result/06-bustrack-flow.md — Button Map
     */
    val selamatDatang = SamplePreset(
        name = "Selamat Datang",
        description = "Pesan selamat datang untuk penumpang",
        indoorDynamic = "Selamat Datang di Bus Transjakarta",
        sideStatic = "TJ|",
        sideDynamic = "Selamat Datang",
    )

    /** All available sample presets */
    val ALL: List<SamplePreset> = listOf(
        rute1kBlokM,
        rute1aPik,
        menujuDepo,
        persiapanLayanan,
        ruteB13Bekasi,
        pesanDarurat,
        selamatDatang,
    )
}
