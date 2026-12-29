# Plugin filegenerator

Generates files in the background and keeps them for a while for the user who asked for them.

## Removal of the temporary files

The daemon `temporaryfilesDaemon` removes the files older than the given number of days. A file that cannot be removed is written in the log with its id, the other files are removed, and it is tried again at the next run.

* `daemon.temporaryfilesDaemon.interval`: seconds between two runs (86400 by default).
* `daemon.temporaryfilesDaemon.days.defore.delete`: days before a file is removed (30 by default). The key is really written `defore`.
