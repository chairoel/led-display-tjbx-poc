package com.mascill.bx.internal

/**
 * True bila controller tidak membalas sama sekali (timeout), setara `Send()` C# yang
 * mengembalikan array kosong. NACK / CRC error adalah [com.mascill.bx.Bx5ProtocolException]
 * dan berarti controller masih menjawab.
 */
internal fun Throwable.isNoResponse(): Boolean = this is java.util.concurrent.TimeoutException
