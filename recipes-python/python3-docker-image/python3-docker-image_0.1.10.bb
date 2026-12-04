SUMMARY = "Docker image reference parser"
DESCRIPTION = "docker-image-py dependency required by SONiC Package Manager."
HOMEPAGE = "https://github.com/realityone/docker-image-py"
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/Apache-2.0;md5=89aea4e17d99a7cacdbeed46a0096b10"

SRC_URI = "https://files.pythonhosted.org/packages/8b/0f/67615788fa02560f365cffa725e684c6655e586deeb50c6b2d69f26c28f0/docker-image-py-${PV}.tar.gz"
SRC_URI[sha256sum] = "2629760de8f230096b7e87aceba07e2e863a72da4da24b914153bee505774af7"

S = "${WORKDIR}/docker-image-py-${PV}"

inherit setuptools3

RDEPENDS:${PN} += "python3-core python3-regex"
