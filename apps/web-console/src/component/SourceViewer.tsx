import Editor from "@monaco-editor/react";
import type { ResolvedFrame } from "../apis/api";

// 片段是「报错行 ±15 行」的截取（Java 侧 SourceMapResolver 的约定），
// 所以片段的第 1 行对应原文件的 max(1, line - 15) 行
export default function SourceViewer({ frame }: { frame: ResolvedFrame }) {
  const startLine = Math.max(1, frame.line - 15);
  const highlightLine = frame.line - startLine + 1; // 报错行在片段中的序号
  const language = frame.fileName.endsWith(".ts") ? "typescript" : "javascript";

  return (
    <div className="source-viewer">
      <div className="source-path">
        {frame.fileName}:{frame.line}:{frame.column}
      </div>
      <Editor
        height="420px"
        language={language}
        theme="vs-dark"
        value={frame.snippet}
        onMount={(editor, monaco) => {
          // deltaDecorations 给报错行「贴高亮条」——Monaco 标注行的标准手段
          editor.deltaDecorations(
            [],
            [
              {
                range: new monaco.Range(highlightLine, 1, highlightLine, 1),
                options: {
                  isWholeLine: true,
                  className: "error-line",
                  linesDecorationsClassName: "error-line-gutter",
                },
              },
            ]
          );
        }}
        options={{
          readOnly: true,
          minimap: { enabled: false },
          scrollBeyondLastLine: false,
          fontSize: 13,
          renderLineHighlight: "none",
          // 行号显示原文件的真实行号：片段第 n 行 = 原文件第 n + startLine - 1 行
          lineNumbers: (n) => String(n + startLine - 1),
        }}
      />
    </div>
  );
}