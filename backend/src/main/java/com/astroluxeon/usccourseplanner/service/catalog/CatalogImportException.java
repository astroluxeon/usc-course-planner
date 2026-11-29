package com.astroluxeon.usccourseplanner.service.catalog;

/** Thrown when a catalog file is invalid. The whole import is rolled back. */
public class CatalogImportException extends RuntimeException {
    public CatalogImportException(String message) { super(message); }
    public CatalogImportException(String message, Throwable cause) { super(message, cause); }
}
