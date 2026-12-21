# 第三方组件许可

## sherpa-onnx

- 版本：1.13.8（Android AAR，`sherpa-onnx-static-link-onnxruntime-1.13.8.aar`）
- 许可：Apache License 2.0
- 来源：https://github.com/k2-fsa/sherpa-onnx/releases/tag/v1.13.8
- 用途：在设备本地运行 ONNX 语音合成模型

## ONNX Runtime

- 许可：MIT
- 随 sherpa-onnx 静态链接包一起提供

## Piper en_US lessac low（int8）

- 模型：`vits-piper-en_US-lessac-low-int8.onnx`
- 模型许可：MIT（Piper 声音模型）
- 训练数据：Blizzard 2013 Lessac，数据许可见 https://www.cstr.ed.ac.uk/projects/blizzard/2013/lessac_blizzard2013/license.html
- 来源：https://github.com/k2-fsa/sherpa-onnx/releases/tag/tts-models
- 用途：英语单词与例句的离线语音合成

项目仅内置一个美声音色。英音与中文题干朗读仍使用系统 TTS，失败时静默跳过或显示文字。
