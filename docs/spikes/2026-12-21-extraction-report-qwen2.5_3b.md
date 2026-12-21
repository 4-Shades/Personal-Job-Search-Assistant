# Extraction spike report

| | |
|---|---|
| Run | 2026-12-21T17:47:51 |
| Model | `qwen2.5:3b` |
| Model digest | `357c53fb659c5076de1d65ccb0b397446227b71a42be9d1603d46168015c9e4b` |
| Prompt | v0 |
| Settings | temperature 0.0, seed 42, context 8192 |
| Sample | 20 descriptions from `/jobs/labeled` |

## Summary

| Measure | Result | Target |
|---|---|---|
| **Required skill recall (SRS-76)** | **77.5%** (145 of 187) | 90.0% not met |
| Required recall in the right list (skills vs technologies) | 48.7% | Informational |
| Required items extracted only as preferred | 3 | |
| Extracted required items matching no label | 9 of 154 (5.8%) | |
| Preferred recall | 86.0% (37 of 43) | |
| Required qualification recall | 90.9% (10 of 11) | |
| Minimum years correct | 10 of 20 | |
| Work arrangement correct | 20 of 20 | |
| Deadline correct | 19 of 20 | |
| Valid on first attempt | 20 of 20 | |
| Valid within 3 attempts | 20 of 20 | |
| Time per extraction (first attempt) | mean 3.1 s, median 2.5 s, max 8.5 s | 60.0 s met |
| Slowest job including retries | 8.5 s | |
| Warm-up call (loads the model) | 3.1 s | |

## Per description

| Job | Recall | Strict | Pref | Years | Arr. | Deadline | Attempts | Time | Missed required | Extras |
|---|---|---|---|---|---|---|---|---|---|---|
| jd-01 | 6/7 | 6/7 | 2/2 | **no** | yes | yes | 1 | 2.5 s | relational databases |  |
| jd-02 | 5/8 | 5/8 | 1/1 | **no** | yes | yes | 1 | 2.5 s | data cleaning, dashboards, presenting findings | data analysis |
| jd-03 | 9/9 | 9/9 | 3/3 | **no** | yes | yes | 1 | 4.8 s |  | test design, web applications |
| jd-04 | 7/9 | 4/9 | 3/3 | yes | yes | yes | 1 | 8.5 s | responsive design, state management |  |
| jd-05 | 10/14 | 9/14 | 2/3 | **no** | yes | yes | 1 | 4.1 s | infrastructure as code, CI/CD, containerization, scripting |  |
| jd-06 | 6/8 | 3/8 | 2/3 | yes | yes | yes | 1 | 2.0 s | REST API, Android |  |
| jd-07 | 10/11 | 10/11 | 0/0 | **no** | yes | yes | 1 | 2.9 s | communication |  |
| jd-08 | 6/9 | 2/9 | 2/2 | yes | yes | yes | 1 | 2.0 s | SOLID, stored procedures, .NET |  |
| jd-09 | 9/11 | 2/11 | 3/3 | yes | yes | **no** | 1 | 2.3 s | responsive design, deployment |  |
| jd-10 | 7/9 | 3/9 | 2/3 | yes | yes | yes | 1 | 2.4 s | data pipelines, workflow orchestration |  |
| jd-11 | 7/10 | 3/10 | 3/3 | yes | yes | yes | 1 | 2.5 s | regression, classification, model evaluation |  |
| jd-12 | 7/10 | 5/10 | 1/1 | **no** | yes | yes | 1 | 2.9 s | requirements gathering, user stories, data validation | Business Analyst |
| jd-13 | 7/8 | 7/8 | 3/4 | **no** | yes | yes | 1 | 3.8 s | MITRE ATT&CK | monitoring, escalate, security alerts |
| jd-14 | 9/12 | 2/12 | 2/3 | yes | yes | yes | 1 | 4.1 s | authentication, automated testing, ORM |  |
| jd-15 | 9/12 | 6/12 | 0/0 | **no** | yes | yes | 1 | 2.3 s | network design, PRTG, Zabbix |  |
| jd-16 | 3/7 | 2/7 | 1/1 | yes | yes | yes | 1 | 1.9 s | technical writing, reading code, JavaScript, Python |  |
| jd-17 | 6/7 | 6/7 | 3/3 | yes | yes | yes | 1 | 2.5 s | usability testing | design web and mobile products, user testing |
| jd-18 | 9/10 | 2/10 | 2/2 | **no** | yes | yes | 1 | 2.5 s | integrations |  |
| jd-19 | 7/10 | 5/10 | 2/3 | **no** | yes | yes | 1 | 3.4 s | code reviews, RabbitMQ, NATS |  |
| jd-20 | 6/6 | 0/6 | 0/0 | yes | yes | yes | 1 | 1.6 s |  |  |
