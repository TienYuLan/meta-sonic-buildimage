# Client library only; SONiC's redis-server lives in docker-database (Debian libhiredis has no such dependency).
RDEPENDS:${PN}:remove = "redis"
