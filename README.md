# Folio PDF

Create, edit, combine and summarize PDFs offline. The desktop edition runs from a single HTML file with its fonts, PDF engine and English OCR data included.

## Open on desktop

Download the repository as a ZIP, extract it and open **FolioPDF.html** in Chrome or Edge. No installation, account or API key is needed. Save your work before closing the tab.

1. Choose PDFs or images, or start with a blank page.
2. Open the page grid to reorder, rotate, duplicate or delete pages. Use the toolbar to add text, highlights, drawings or a handwritten signature.
3. Select **Download PDF** to save your document. Leave the page selection blank for all pages or enter a range such as `1-3, 5`.

**Tools** can split a PDF, export JPGs, compress pages, add page numbers or watermarks, flatten edits and extract text. **Summary** selects sentences from the document and links them to the source pages. Check the original when using OCR, especially for tables, equations and handwriting.

## Document handling

- Use trusted, unlocked PDFs. Import up to 64 files or 80 MB per batch, with a maximum of 2,000 PDF pages per workspace. Large scans may exhaust memory.
- Keep the originals. Covering text does not guarantee secure redaction. A drawn signature is a visual mark. Editing can affect forms, links, bookmarks or digital signatures.
- Flattening and compression turn pages into images. Compression can increase file size. Merged files may retain active content. Exports have no added encryption.

See [third-party notices](THIRD_PARTY_NOTICES.txt) or open **Help → Open-source notices** in the app.

## Build for Android

Use JDK 17, Gradle 8.11.1 and the Android SDK with platform 36. Point `ANDROID_HOME` at the SDK and run the following from the project root. The first build needs access to Gradle dependencies.

```sh
cd android
gradle :app:assembleDebug
```

The debug APK is written to `android/app/build/outputs/apk/debug/app-debug.apk`. Use Android 10 or newer with an up-to-date System WebView. The build packages the desktop HTML as an app asset and removes the desktop helper connection from its content policy.

Android uses the system document picker and requests neither Internet nor broad storage permissions. The app requests screenshot blocking and limits individual exports to 80 MB. Save before leaving the app. There is no background autosave.

Keep signing keys private. A debug build cannot replace an installation signed with another key. Back up any exported files before switching installations.

## Optional local summaries on desktop

The built-in summary works offline without a model. To rewrite those excerpts locally, install [Python 3.10+](https://www.python.org/downloads/) and [Ollama](https://ollama.com/download). Set `OLLAMA_NO_CLOUD=1` in the Ollama service environment and restart Ollama for local-only use. Download the model once, then start the helper from the repository root.

```sh
ollama pull qwen2.5:3b
python3 LocalAI.py
```

On Windows, use `py -3 LocalAI.py` for the second command. In the new browser tab, select **Summary → Rewrite with local Ollama**. The helper sends selected sentences and your focus topic to Ollama at `127.0.0.1:11434`. The model can make mistakes. Verify its claims against the cited pages. If it fails, the original excerpts remain available.

Keep the temporary session URL private. Press Ctrl+C in the terminal to stop the helper.

## Tests

Run `python3 -m unittest discover -s tests -v` from the project root. The tests check embedded script hashes, notices, Android permissions and local helper access. They use a simulated model response and need no model download.

With Node.js 20 or newer, run `node tests/pdf-engine.mjs` to test PDF creation, merging, rotation and export against the bundled engine.

## Version history

| Version | Included in this repository |
| --- | --- |
| v1.0.0 | Standalone desktop editor, English OCR and extractive summaries |
| v2.0.0 | Android wrapper, document picker and Gradle project |
| v3.0.0 | Optional local Ollama launcher and automated checks |
