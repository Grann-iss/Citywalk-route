# 页面接口契约

`openapi.yaml` 是 OpenAPI 3.1.0 设计稿。本轮所有 operation 均为 `x-implementation-status: planned`；Android 页面不向这些地址发送请求。没有在线 Swagger 服务，也没有生成假数据服务器。

可导入支持 OpenAPI 3.1 的本地文档工具阅读；不要把包含个人轨迹的样例上传第三方工具。

验证命令（Python 3，依赖 PyYAML、jsonschema）：

```powershell
python Citywalk/contracts/validate_contract.py
```

检查包括 YAML 解析、内部引用、operationId 唯一性、路径参数、响应样例与 JSON Schema 一致性。该检查不是完整的 OpenAPI 官方规范验证器，也不能证明服务端已实现接口。

更改流程：先更新页面映射和契约，后续服务端实现时增加请求/响应契约测试，再标记 implemented；不要只修改文档状态而没有运行证据。
