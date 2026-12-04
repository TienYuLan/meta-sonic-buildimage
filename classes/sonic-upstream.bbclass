# Recipes that consume files from upstream sonic-buildimage inherit this class.
# It fails the parse unless SONIC_UPSTREAM_DIR is a git checkout at SONIC_UPSTREAM_REV.

python __anonymous() {
    import os
    import subprocess

    upstream = os.path.realpath(d.getVar('SONIC_UPSTREAM_DIR'))
    pinned = d.getVar('SONIC_UPSTREAM_REV')

    try:
        head = subprocess.check_output(
            ['git', '-C', upstream, 'rev-parse', 'HEAD'],
            stderr=subprocess.STDOUT, universal_newlines=True).strip()
    except (OSError, subprocess.CalledProcessError) as e:
        bb.fatal('SONIC_UPSTREAM_DIR (%s) is not a git checkout: %s' % (upstream, e))

    if head != pinned:
        bb.fatal('SONIC_UPSTREAM_DIR is at %s but SONIC_UPSTREAM_REV pins %s. '
                 'Check out the pinned commit or update SONIC_UPSTREAM_REV in conf/layer.conf.'
                 % (head, pinned))

    d.setVar('SONIC_UPSTREAM_DIR', upstream)
}
