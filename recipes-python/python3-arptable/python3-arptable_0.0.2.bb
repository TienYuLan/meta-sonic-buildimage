SUMMARY = "python-arptable"
LICENSE = "CLOSED"

SRC_URI = "https://files.pythonhosted.org/packages/1c/2e/490f5faada1adf2eb1c21cc0ed0a7c24914715bfe74e0ef5fe6521075cb7/python_arptable-0.0.2.tar.gz"
SRC_URI[sha256sum] = "5304cb119e8cce031229f3fc195ad5d9dd669c356891b5598b0e8d27bbce5bfe"

S = "${WORKDIR}/python_arptable-0.0.2"

inherit setuptools3
