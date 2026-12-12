import { DiffEditor } from "@monaco-editor/react";

interface DiffSection {
  fileName: string;
  original: string;
  modified: string;
}

// 把 unified diff 文本拆成「修改前 / 修改后」两份文本——DiffEditor 要的就是这一对。
// 一个补丁可能含多个文件（---/+++ 开头分段），每段各出一个对照框。
function parseUnifiedDiff(patch: string): DiffSection[] {
  const sections: DiffSection[] = [];
  let current: DiffSection | null = null;
  let orig: string[] = [];
  let mod: string[] = [];

  const flush = () => {
    if (current) {
      sections.push({
        ...current,
        original: orig.join("\n"),
        modified: mod.join("\n"),
      });
    }
    orig = [];
    mod = [];
  };

  for (const line of patch.split("\n")) {
    if (line.startsWith("--- a/")) {
      flush();
      current = { fileName: line.slice(6), original: "", modified: "" };
    } else if (line.startsWith("+++ b/")) {
      if (current) current.fileName = line.slice(6);
    } else if (line.startsWith("@@") || line.startsWith("\\")) {
      // hunk 头（行号定位）和「文件末尾无换行」标记，对照视图用不上
    } else if (current && line.startsWith("+")) {
      mod.push(line.slice(1));
    } else if (current && line.startsWith("-")) {
      orig.push(line.slice(1));
    } else if (current) {
      // 上下文行（空格开头）和空行：两边都算
      orig.push(line.startsWith(" ") ? line.slice(1) : line);
      mod.push(line.startsWith(" ") ? line.slice(1) : line);
    }
  }
  flush();
  return sections;
}

export default function DiffView({ patch }: { patch: string }) {
  const sections = parseUnifiedDiff(patch);
  return (
    <>
      {sections.map((s, i) => (
        <div key={i} className="diff-section">
          <div className="source-path">{s.fileName}</div>
          <DiffEditor
            height="320px"
            language="javascript"
            theme="vs-dark"
            original={s.original}
            modified={s.modified}
            options={{
              readOnly: true,
              renderSideBySide: true,
              minimap: { enabled: false },
              fontSize: 12,
              scrollBeyondLastLine: false,
            }}
          />
        </div>
      ))}
    </>
  );
}
