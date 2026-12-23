Catalogue parser fixtures captured on 14 November 2026

These files contain only the public metadata needed to reproduce the parser
tests. The tests run offline. The fixtures exclude account data, request
headers, cookies, tokens, tracking fields, stream URLs, lyrics and media.

public-search.json contains four rows from a signed-out search.
library-shelf.json puts three public album rows into the same container used
for liked tracks. This tests the response format. It cannot verify access to
a private library.

artist-albums.json and the two album fixtures cover edition and artwork bugs.
The selected seven-track edition includes two alternate versions. Keep the
browse parameters on the album card so the parser requests that edition and
preserves its order. Other shelves must stay out of the queue.

The six-track album omits all row thumbnails. Use the primary album header
for missing covers, falling back to the selected album card. Preserve any
explicit row artwork and ignore artist avatars and related releases.
