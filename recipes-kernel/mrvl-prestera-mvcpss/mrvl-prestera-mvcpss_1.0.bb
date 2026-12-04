SUMMARY = "Marvell Prestera mvcpss kernel module for rd98dx35xx_cn9131"
DESCRIPTION = "mvcpss.ko built the way upstream SONiC builds it for \
rd98dx35xx_cn9131: sources from platform/marvell-prestera/mrvl-prestera/\
drivers/generic and the sub-drivers selected in \
platform/marvell-prestera/sonic-platform-marvell/debian/rules."
LICENSE = "GPL-2.0-only"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/GPL-2.0-only;md5=801f80980d171dd6425610833a22dbe6"

inherit module sonic-upstream

FILESEXTRAPATHS:prepend := "${SONIC_UPSTREAM_DIR}/platform/marvell-prestera/mrvl-prestera/drivers/:"
SRC_URI = "file://generic"

S = "${WORKDIR}/generic/cpssEnabler/linuxNoKernelModule/drivers"

# PCI and interrupt drivers only, as upstream does for rd98dx35xx_cn9131.
# Without the DMA driver there is no /dev/mvdma, so libsai allocates its DMA
# blocks from hugepages (default_hugepagesz=32M in upstream installer.conf).
MVCPSS_KM_CONFIG ?= "CONFIG_KM_MVPCI=y CONFIG_KM_MVINT=y"

# The driver Makefile is a kbuild file; build it as an external module.
# Upstream installs mvcpss.ko under kernel/extra.
EXTRA_OEMAKE += "-C ${STAGING_KERNEL_DIR} M=${S} INSTALL_MOD_DIR=kernel/extra ${MVCPSS_KM_CONFIG}"
MAKE_TARGETS = "modules"
