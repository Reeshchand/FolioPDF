# Folio PDF 4

Read, edit and combine PDFs on Android and desktop. **Ask PDF** shows a written answer alongside links to the relevant pages. PDF export is a separate editor action.

## Read a summary on Android

1. Choose **Summarize PDF** and pick a document. You can also open a PDF from your file manager and tap **Ask PDF** in the toolbar.
2. Choose **Gemini 3.1 Flash-Lite**. Leave the question blank for a summary, or ask a specific question such as “What changed between the two experiments?” Choose pages, length and English OCR as needed.
3. Tap **Summarize** or **Ask**. Review the native confirmation, enter your personal [Google AI Studio key](https://aistudio.google.com/apikey) and select **Send**. Your Gemini quota and billing apply.
4. Read the answer, copy it or ask a follow-up. Tap a page reference to inspect the original. Reopen **Ask PDF** to resume. Editing the pages clears the thread.

**Without a key**, choose **Offline excerpts** for ranked source sentences. For long selections this samples text across pages. Alternatively, **Share prompt with another app** sends a prepared question and selected text through the Android share sheet. Choose an app you trust and read its reply there. The share limit is 50,000 source characters.

## How it works

- The Android app uses Java, WebView, the Storage Access Framework and WebMessagePort. An offline HTML, CSS and JavaScript editor runs inside the WebView. PDF.js renders pages and extracts text, pdf-lib writes PDFs, Tesseract.js runs English OCR and fflate creates ZIP files.
- The native Java client uses HTTPS and the Gemini REST generateContent endpoint. The WebView cannot make network requests. The key is entered in a native dialog and kept in memory for the open document. Closing the document clears it. No shared key is included. For a hosted service, keep the service credential on an authenticated backend.
- Gemini receives extracted text from the selected pages, the question, instructions and up to three recent Gemini exchanges. It does not receive the PDF file, page images or the filename. The reader limits a request to 640,000 characters including context. Select fewer pages if necessary.
- Read only documents you are permitted to share with the selected service. Text extraction can include hidden content. Scans, tables, formulas, charts and multilingual pages may lose information. Check answers and citations against the original. If the first Gemini call fails, the reader identifies the error and displays offline excerpts.

## Open on desktop

Download the repository as a ZIP, extract it and open **FolioPDF.html** in Chrome, Brave or Edge. No installation, account or API key is needed. Save your work before closing the tab.

1. Choose PDFs or images, or start with a blank page.
2. Open the page grid to reorder, rotate, duplicate or delete pages. Use the toolbar to add text, highlights, drawings or a handwritten signature.
3. Select **Download PDF** to save your document. Leave the page selection blank for all pages or enter a range such as `1-3, 5`.

**Tools** can split a PDF, export JPGs, compress pages, add page numbers or watermarks, flatten edits and extract text. **Ask PDF** works in offline excerpt mode when opened as a local file. Check the original when using OCR, especially for tables, equations and handwriting.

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

Android uses the system document picker and requests only the Internet permission for Gemini. The app requests screenshot blocking and limits individual exports to 80 MB. Save before leaving the app. There is no background autosave.

Keep signing keys private. A debug build cannot replace an installation signed with another key. Back up any exported files before switching installations.

## Optional desktop AI

Start `LocalAI.py` with Python 3.10 or newer. For Gemini, set `GEMINI_API_KEY` in the helper process environment before launch. Keep it out of source control. Open **Ask PDF**, select Gemini and review the selected pages before submitting. The loopback helper forwards the request to Google. No Ollama installation is needed for this mode.

### Local Ollama

The built-in summary works offline without a model. To rewrite those excerpts locally, install [Python 3.10+](https://www.python.org/downloads/) and [Ollama](https://ollama.com/download). Set `OLLAMA_NO_CLOUD=1` in the Ollama service environment and restart Ollama for local-only use. Download the model once, then start the helper from the repository root.

```sh
ollama pull qwen2.5:3b
python3 LocalAI.py
```

On Windows, use `py -3 LocalAI.py` for the second command. In the new browser tab, select **Ask PDF → Local Ollama**. The helper sends selected sentences and your focus topic to Ollama at `127.0.0.1:11434`. The model can make mistakes. Verify its claims against the cited pages. If it fails, the original excerpts remain available.

Keep the temporary session URL private. Press Ctrl+C in the terminal to stop the helper.

## Reader development

Edit `web/reader.js` and `web/reader.css`, then run `python3 tools/bundle_reader.py`. This refreshes the portable HTML and its script integrity hashes. The Android build uses that same file.

## Tests

Run `python3 -m unittest discover -s tests -v` from the project root. The tests check embedded script hashes, notices, Android permissions and local helper access. They use a simulated model response and need no model download.

With Node.js 20 or newer, run `node tests/pdf-engine.mjs` to test PDF creation, merging, rotation and export against the bundled engine. Run `node tests/reader.mjs` with Node.js 24 to check extraction from a generated two-page PDF, selection boundaries, the message protocol, page links, follow-ups and error recovery using simulated API replies.

## Version history

| Version | Included in this repository |
| --- | --- |
| v1.0.0 | Standalone desktop editor, English OCR and extractive summaries |
| v2.0.0 | Android wrapper, document picker and Gradle project |
| v3.0.0 | Optional local Ollama launcher and automated checks |
| v4.0.0 | On-screen Gemini summaries, PDF chat, linked citations, Android Open With and offline fallback |
