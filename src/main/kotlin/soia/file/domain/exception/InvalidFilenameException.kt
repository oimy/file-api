package soia.file.domain.exception

class InvalidFilenameException(cause: Throwable? = null) : RuntimeException("invalid filename", cause)