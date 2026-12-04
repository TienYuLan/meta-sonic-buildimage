# cryptography (Rust bindings) loads the OpenSSL legacy provider on import and
# raises RuntimeError when it is missing. Debian's libssl3, which upstream SONiC
# containers use, ships the provider in the library package. OE splits it into
# openssl-ossl-module-legacy, which libcrypto only recommends, and the SONiC
# container images do not install recommendations (NO_RECOMMENDATIONS = "1").
RDEPENDS:${PN}:append:class-target = " openssl-ossl-module-legacy"
