# Split the CLI into its own package so the host image can keep the SONiC
# wrapper from base-image-files while the database container gets the real tool.
PACKAGE_BEFORE_PN += "${PN}-cli"
FILES:${PN}-cli = "${bindir}/redis-cli"
