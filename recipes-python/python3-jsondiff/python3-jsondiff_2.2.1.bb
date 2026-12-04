SUMMARY = "Diff JSON and JSON-like structures in Python"
HOMEPAGE = "https://github.com/xlwings/jsondiff"
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/MIT;md5=0835ade698e0bcf8506ecda2f7b4f302"

SRC_URI[sha256sum] = "658d162c8a86ba86de26303cd86a7b37e1b2c1ec98b569a60e2ca6180545f7fe"

inherit pypi setuptools3

PYPI_PACKAGE = "jsondiff"

BBCLASSEXTEND = "native"