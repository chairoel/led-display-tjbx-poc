package com.mascill.bx.adapter

/**
 * True bila controller tidak membalas sama sekali (timeout), setara `Send()` C# yang
 * mengembalikan array kosong. NACK / CRC error adalah [com.mascill.bx.access.Bx5ProtocolException]
 * dan berarti controller masih menjawab.
 */
internal fun Throwable.isNoResponse(): Boolean = this is java.util.concurrent.TimeoutException
