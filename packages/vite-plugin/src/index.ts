import type { Plugin } from 'vite'
import path from "node:path"
import { readdir, readFile, unlink } from 'node:fs/promises'

interface IOptions {
    appKey: string
    appSecret: string
    endpoint: string
    release?: string
}

async function uploadMap(filePath: string, options: Required<IOptions>) {
    const fileName = path.basename(filePath)
    const bytes = await readFile(filePath)
    const body = new FormData()
    body.append("release", options.release)
    body.append("fileName", fileName)
    body.append("file", new File([bytes], fileName))
    const response = await fetch(options.endpoint, {
        method: "POST",
        headers: {
            "X-App-Key": options.appKey,
            "x-App-Secret": options.appSecret,
        },
        body,
    })
    if (!response.ok) {
        throw new Error(`${fileName} 上传失败: ${response.status}`)
    }
    await unlink(filePath)
}

export function tracepilot(options: IOptions): Plugin {
    const release = options.release ?? process.env.GIT_SHA ?? "dev"
    let outDir = ""
    return {
        name: "tracepilot",
        config: () => ({ build: { sourcemap: "hidden" } }),
        configResolved(config) {
            outDir = path.resolve(config.root, config.build.outDir)
        },
        async closeBundle() {
            const entries = await readdir(outDir, { recursive: true })
            const mapFiles = entries
                .filter((entry) => entry.endsWith(".map"))
                .map((entry) => path.join(outDir, entry))
            if (mapFiles.length === 0) return

            // 限制上传并发数为 3，避免大型项目一次打满后端连接
            const resolvedOptions: Required<IOptions> = { ...options, release }
            let index = 0
            const workers = Array.from({ length: Math.min(3, mapFiles.length) }, async () => {
                while (index < mapFiles.length) {
                    const current = mapFiles[index++]
                    await uploadMap(current, resolvedOptions)
                }
            })
            await Promise.all(workers)
        }
    }

}

