#!/bin/sh
# Regenerates README.pdf from README.md (needs pandoc + wkhtmltopdf). Run from the project root.
set -e
pandoc README.md -f gfm -t html5 --standalone --metadata title="Advanced Student Management System - README" --css docs/pdf-style.css -o README.html
sed -i "s#<header id=\"title-block-header\">#<header id=\"title-block-header\" style=\"display:none\">#" README.html
wkhtmltopdf --enable-local-file-access --page-size A4 --margin-top 14mm --margin-bottom 14mm --margin-left 12mm --margin-right 12mm --footer-center "Page [page] of [topage]" --footer-font-size 8 README.html README.pdf
rm README.html
