# SPEC-Driven Development 约束文档
- 参考 Notion Page ID: 37d0ec7a4b9280bd8c84c922f57f6d3e

# 全局研发环境与行为准则
- 参考 Notion Page ID: 37d0ec7a4b928005aee8d863af5b2518

# 开源车联网研发与行为准则
- 参考 Notion Page ID: 37d0ec7a4b92802d8915c7c310e24486

# 当前项目需求文档
- 参考 Notion Page ID: e9d0ec7a4b92833091ea01a019cc232d
- 变更记录 Notion Page ID: 8070ec7a4b92837d8874010b03e35c0c

# 当前项目设计文档
- 参考 Notion Page ID: 0ab0ec7a4b9283f7be01815d69051749
- 变更记录 Notion Page ID: 8440ec7a4b92823a948101e2170c7e8d

# 当前项目系统架构文档
- 参考 Notion Page ID: 2d60ec7a4b92821eb4ca01276b29927f

# 当前项目功能架构文档
- 参考 Notion Page ID: 6ea0ec7a4b9283b9aa4a81f87c27fa79

# 当前项目数据库文档
- 参考 Notion Page ID: d5b0ec7a4b9282389f8001617010e240

# 当前项目错误码文档
- 参考 Notion Page ID: 3f80ec7a4b9282ff95b28190f90eb9fb

# graphify

This project has a graphify knowledge graph at graphify-out/.

Rules:
- Before answering architecture or codebase questions, read graphify-out/GRAPH_REPORT.md for god nodes and community structure
- If graphify-out/wiki/index.md exists, navigate it instead of reading raw files
- For cross-module "how does X relate to Y" questions, prefer `graphify query "<question>"`, `graphify path "<A>" "<B>"`, or `graphify explain "<concept>"` over grep — these traverse the graph's EXTRACTED + INFERRED edges instead of scanning files
- After modifying code files in this session, run `graphify update .` to keep the graph current (AST-only, no API cost)
