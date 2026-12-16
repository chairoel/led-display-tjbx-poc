package com.mascill.bx.adapter

/**
 * Exception for BX-5 protocol errors.
 */
class Bx5ProtocolException(message: String) : Exception(message)

/**
 * True bila controller tidak membalas sama sekali (timeout), setara `Send()` C# yang
 * mengembalikan array kosong. NACK / CRC error adalah [Bx5ProtocolException] dan
 * berarti controller masih menjawab.
 */
internal fun Throwable.isNoResponse(): Boolean = this is java.util.concurrent.TimeoutException
