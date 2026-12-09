#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Markdown to HTML, DOCX, and PDF converter for SumoRoboto documentation.
"""

import os
import subprocess
import sys

# Ensure Backend/venv packages are importable if needed
venv_site = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "Backend", "venv", "lib", "python3.15", "site-packages"))
if os.path.exists(venv_site) and venv_site not in sys.path:
    sys.path.insert(0, venv_site)

import markdown

REPO_ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
DOCS_DIR = os.path.join(REPO_ROOT, "Docs")
MD_PATH = os.path.join(DOCS_DIR, "APPLICATION_DOCUMENTATION.md")
HTML_PATH = os.path.join(DOCS_DIR, "APPLICATION_DOCUMENTATION.html")
DOCX_PATH = os.path.join(DOCS_DIR, "APPLICATION_DOCUMENTATION.docx")
PDF_PATH = os.path.join(DOCS_DIR, "APPLICATION_DOCUMENTATION.pdf")

CSS_STYLES = """
@page {
    size: A4;
    margin: 22mm 20mm 22mm 20mm;
    @bottom-center {
        content: counter(page);
    }
}
body {
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Helvetica, Arial, sans-serif;
    font-size: 11pt;
    line-height: 1.6;
    color: #1a1a1a;
    background-color: #ffffff;
    margin: 0;
    padding: 0;
}
h1, h2, h3, h4, h5, h6 {
    color: #0f172a;
    font-weight: 700;
    page-break-after: avoid;
    break-after: avoid;
}
h1 {
    font-size: 24pt;
    margin-top: 0;
    margin-bottom: 16px;
    padding-bottom: 8px;
    border-bottom: 2px solid #2563eb;
    color: #1e3a8a;
}
h2 {
    font-size: 16pt;
    margin-top: 28px;
    margin-bottom: 12px;
    padding-bottom: 6px;
    border-bottom: 1px solid #e2e8f0;
    color: #1e40af;
}
h3 {
    font-size: 13pt;
    margin-top: 20px;
    margin-bottom: 8px;
    color: #334155;
}
p {
    margin-top: 0;
    margin-bottom: 12px;
    text-align: justify;
}
ul, ol {
    margin-top: 0;
    margin-bottom: 12px;
    padding-left: 24px;
}
li {
    margin-bottom: 4px;
}
code {
    font-family: ui-monospace, SFMono-Regular, "SF Mono", Menlo, Consolas, monospace;
    font-size: 9.5pt;
    background-color: #f1f5f9;
    color: #0f172a;
    padding: 2px 5px;
    border-radius: 4px;
    border: 1px solid #e2e8f0;
}
pre {
    background-color: #f8fafc;
    border: 1px solid #cbd5e1;
    border-radius: 6px;
    padding: 12px;
    overflow-x: auto;
    page-break-inside: avoid;
    break-inside: avoid;
    margin-bottom: 14px;
}
pre code {
    background-color: transparent;
    padding: 0;
    border: none;
    font-size: 9pt;
    color: #1e293b;
}
blockquote {
    margin: 12px 0;
    padding: 8px 16px;
    border-left: 4px solid #3b82f6;
    background-color: #eff6ff;
    color: #1e3a8a;
    border-radius: 0 4px 4px 0;
}
blockquote p {
    margin: 0;
}
table {
    width: 100%;
    border-collapse: collapse;
    margin: 16px 0;
    page-break-inside: avoid;
    break-inside: avoid;
    font-size: 10pt;
}
th, td {
    padding: 8px 12px;
    border: 1px solid #cbd5e1;
    text-align: left;
}
th {
    background-color: #f1f5f9;
    font-weight: 600;
    color: #1e293b;
}
tr:nth-child(even) td {
    background-color: #f8fafc;
}
hr {
    border: none;
    border-top: 1px solid #e2e8f0;
    margin: 24px 0;
}
"""

def main():
    print(f"Reading {MD_PATH}...")
    with open(MD_PATH, "r", encoding="utf-8") as f:
        md_text = f.read()

    # Convert Markdown to HTML
    extensions = ["extra", "toc", "sane_lists", "tables", "fenced_code"]
    html_content = markdown.markdown(md_text, extensions=extensions)

    full_html = f"""<!DOCTYPE html>
<html lang="hu">
<head>
<meta charset="utf-8">
<title>SumoRoboto Android Alkalmazás – Rendszertervezési és Működési Dokumentáció</title>
<style>
{CSS_STYLES}
</style>
</head>
<body>
{html_content}
</body>
</html>
"""

    print(f"Writing {HTML_PATH}...")
    with open(HTML_PATH, "w", encoding="utf-8") as f:
        f.write(full_html)
    print("HTML created successfully.")

    # Convert to DOCX via textutil
    print(f"Converting HTML to DOCX ({DOCX_PATH})...")
    res_docx = subprocess.run(["textutil", "-convert", "docx", HTML_PATH, "-output", DOCX_PATH], capture_output=True, text=True)
    if res_docx.returncode == 0:
        print(f"DOCX created successfully: {DOCX_PATH}")
    else:
        print(f"DOCX conversion error: {res_docx.stderr}")

    # Convert to PDF via Brave Browser
    brave_path = "/Applications/Brave Browser.app/Contents/MacOS/Brave Browser"
    if os.path.exists(brave_path):
        print(f"Converting HTML to PDF via headless Brave ({PDF_PATH})...")
        cmd_pdf = [
            brave_path,
            "--headless",
            "--disable-gpu",
            "--no-pdf-header-footer",
            f"--print-to-pdf={PDF_PATH}",
            f"file://{HTML_PATH}"
        ]
        res_pdf = subprocess.run(cmd_pdf, capture_output=True, text=True)
        if os.path.exists(PDF_PATH) and os.path.getsize(PDF_PATH) > 0:
            print(f"PDF created successfully: {PDF_PATH} ({os.path.getsize(PDF_PATH)} bytes)")
        else:
            print(f"PDF generation output: {res_pdf.stderr}")
    else:
        print("Brave Browser not found for PDF export.")

if __name__ == "__main__":
    main()
