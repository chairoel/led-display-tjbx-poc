package com.tije.led.poc.domain.adapter

import com.mascill.bx.model.LogEntry as BxLogEntry
import com.mascill.bx.model.RunningTextPayload as BxPayload
import com.mascill.bx.model.SectionPayload as BxSection
import com.mascill.bx.model.TextColor as BxTextColor
import com.tije.led.poc.domain.model.LogEntry
import com.tije.led.poc.domain.model.RunningTextPayload
import com.tije.led.poc.domain.model.SectionPayload
import com.tije.led.poc.domain.model.TextColor

/** Salinan payload app ke tipe yang dipahami modul BX. Warna dipetakan lewat nama enum. */
fun RunningTextPayload.toBxPayload(): BxPayload = BxPayload(
    indoor = indoor.toBxSection(),
    side = side.toBxSection(),
    frontRear = frontRear.toBxSection(),
)

private fun SectionPayload.toBxSection(): BxSection = BxSection(
    staticText = staticText,
    staticColor = staticColor.toBxColor(),
    dynamicText = dynamicText,
    dynamicColor = dynamicColor.toBxColor(),
    enabled = enabled,
)

private fun TextColor.toBxColor(): BxTextColor = BxTextColor.valueOf(name)

/** Salinan entri log BX ke tipe log yang ditampilkan tab Log. */
fun BxLogEntry.toAppLog(): LogEntry = LogEntry(
    timestamp = timestamp,
    direction = LogEntry.LogDirection.valueOf(direction.name),
    rawData = rawData?.copyOf(),
    message = message,
)
