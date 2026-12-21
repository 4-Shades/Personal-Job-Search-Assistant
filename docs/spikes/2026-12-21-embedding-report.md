# Embedding spike report

Sample: 20 evidence items, 39 requirements (24 Strong, 5 Partial, 10 Missing). Similarity is cosine; each requirement takes its best-matching evidence item.

| Model | Runs | Load | Per item | Top-1 relevant | Strong in top 3 | Mean best similarity (Strong / Partial / Missing) | Best thresholds (Strong / Partial) | Labeled correctly | Overclaims |
|---|---|---|---|---|---|---|---|---|---|
| all-MiniLM-L6-v2 (quantized) | in-process | 993 ms | 2 ms | 26 of 29 | 28 of 28 | 0.50 / 0.32 / 0.30 | 0.34 / 0.32 | 30 of 39 | 5 |
| bge-small-en-v1.5 (quantized) | in-process | 607 ms | 2 ms | 27 of 29 | 28 of 28 | 0.76 / 0.68 / 0.61 | 0.68 / 0.68 | 33 of 39 | 3 |
| embeddinggemma | Ollama | 2961 ms | 42 ms | 24 of 29 | 28 of 28 | 0.63 / 0.53 / 0.52 | 0.57 / 0.57 | 30 of 39 | 3 |

## Best similarity per requirement

| Requirement | Expected | all-MiniLM-L6-v2 (quantized) | bge-small-en-v1.5 (quantized) | embeddinggemma |
|---|---|---|---|---|
| Spring Boot | STRONG | 0.46 | 0.79 | 0.64 |
| REST API design | STRONG | 0.48 | 0.74 | 0.60 |
| Java | STRONG | 0.71 | 0.77 | 0.58 |
| Kotlin | STRONG | 0.40 | 0.76 | 0.57 |
| Android development | STRONG | 0.37 | 0.70 | 0.68 |
| PostgreSQL | STRONG | 0.66 | 0.83 | 0.61 |
| relational databases | STRONG | 0.49 | 0.76 | 0.57 |
| Git | STRONG | 0.54 | 0.75 | 0.58 |
| unit testing | STRONG | 0.54 | 0.76 | 0.62 |
| React | STRONG | 0.39 | 0.69 | 0.58 |
| TypeScript | PARTIAL | 0.21 (MISSING) | 0.64 (MISSING) | 0.50 (MISSING) |
| Docker | STRONG | 0.63 | 0.85 | 0.72 |
| Kubernetes | PARTIAL | 0.34 | 0.70 (STRONG) | 0.59 (STRONG) |
| Power BI | STRONG | 0.50 | 0.79 | 0.69 |
| data visualization | STRONG | 0.35 | 0.70 | 0.51 (MISSING) |
| pandas | STRONG | 0.53 | 0.74 | 0.67 |
| data cleaning | STRONG | 0.60 | 0.83 | 0.77 |
| technical support | STRONG | 0.33 (PARTIAL) | 0.71 | 0.58 |
| networking fundamentals | PARTIAL | 0.32 | 0.69 (STRONG) | 0.48 (MISSING) |
| technical writing | STRONG | 0.27 (MISSING) | 0.66 (MISSING) | 0.59 |
| machine learning | STRONG | 0.42 | 0.76 | 0.67 |
| TensorFlow | STRONG | 0.57 | 0.79 | 0.63 |
| Agile | STRONG | 0.61 | 0.80 | 0.54 (MISSING) |
| Linux | STRONG | 0.38 | 0.71 | 0.73 |
| scripting | STRONG | 0.60 | 0.76 | 0.68 |
| customer service | STRONG | 0.54 | 0.68 | 0.51 (MISSING) |
| communication skills | PARTIAL | 0.18 (MISSING) | 0.63 (MISSING) | 0.48 (MISSING) |
| Bachelor's degree in Computer Science | PARTIAL | 0.56 (STRONG) | 0.74 (STRONG) | 0.60 (STRONG) |
| Oracle Java certification | STRONG | 0.73 | 0.86 | 0.75 |
| Salesforce Apex | MISSING | 0.42 (STRONG) | 0.63 | 0.44 |
| Terraform | MISSING | 0.27 | 0.65 | 0.54 |
| AWS Certified Solutions Architect | MISSING | 0.34 (PARTIAL) | 0.62 | 0.57 |
| SAP ABAP | MISSING | 0.36 (STRONG) | 0.61 | 0.47 |
| CCNA certification | MISSING | 0.38 (STRONG) | 0.64 | 0.59 (STRONG) |
| Figma | MISSING | 0.17 | 0.53 | 0.51 |
| C# and .NET | MISSING | 0.27 | 0.60 | 0.53 |
| Splunk | MISSING | 0.30 | 0.55 | 0.47 |
| Golang | MISSING | 0.24 | 0.62 | 0.53 |
| Laravel | MISSING | 0.23 | 0.62 | 0.54 |
