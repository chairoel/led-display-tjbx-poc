package com.mascill.bx

/**
 * BX-5 protocol error.
 *
 * Thrown when the controller replies with a NACK, a CRC mismatch, or content this
 * module cannot accept. A timeout or I/O failure is a different exception: the
 * controller did not reply at all.
 */
class Bx5ProtocolException(message: String) : Exception(message)
