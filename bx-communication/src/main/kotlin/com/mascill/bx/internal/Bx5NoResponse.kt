package com.mascill.bx.internal

/**
 * True when the controller did not reply at all (timeout).
 *
 * This matches C# `Send()` returning an empty array. A NACK or CRC error is a
 * [com.mascill.bx.Bx5ProtocolException] and means the controller did reply.
 */
internal fun Throwable.isNoResponse(): Boolean = this is java.util.concurrent.TimeoutException
