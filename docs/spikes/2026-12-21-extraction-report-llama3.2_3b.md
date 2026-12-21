# Extraction spike report

| | |
|---|---|
| Run | 2026-12-21T15:49:18 |
| Model | `llama3.2:3b` |
| Model digest | `a80c4f17acd55265feec403c7aef86be0c25983ab279d83f3bcd3abbcb5b8b72` |
| Prompt | v0 |
| Settings | temperature 0.0, seed 42, context 8192 |
| Sample | 20 descriptions from `/jobs/labeled` |

## Summary

| Measure | Result | Target |
|---|---|---|
| **Required skill recall (SRS-76)** | **86.6%** (162 of 187) | 90.0% not met |
| Required recall in the right list (skills vs technologies) | 69.0% | Informational |
| Required items extracted only as preferred | 1 | |
| Extracted required items matching no label | 13 of 175 (7.4%) | |
| Preferred recall | 81.4% (35 of 43) | |
| Required qualification recall | 90.9% (10 of 11) | |
| Minimum years correct | 20 of 20 | |
| Work arrangement correct | 20 of 20 | |
| Deadline correct | 19 of 20 | |
| Valid on first attempt | 20 of 20 | |
| Valid within 3 attempts | 20 of 20 | |
| Time per extraction (first attempt) | mean 2.7 s, median 2.7 s, max 3.8 s | 60.0 s met |
| Slowest job including retries | 3.8 s | |
| Warm-up call (loads the model) | 3.7 s | |

## Per description

| Job | Recall | Strict | Pref | Years | Arr. | Deadline | Attempts | Time | Missed required | Extras |
|---|---|---|---|---|---|---|---|---|---|---|
| jd-01 | 6/7 | 5/7 | 2/2 | yes | yes | yes | 1 | 2.6 s | relational databases |  |
| jd-02 | 5/8 | 5/8 | 0/1 | yes | yes | yes | 1 | 2.5 s | data cleaning, presenting findings, pandas | Data analysis |
| jd-03 | 9/9 | 8/9 | 3/3 | yes | yes | yes | 1 | 2.5 s |  |  |
| jd-04 | 8/9 | 8/9 | 2/3 | yes | yes | yes | 1 | 2.3 s | Redux |  |
| jd-05 | 11/14 | 10/14 | 2/3 | yes | yes | yes | 1 | 3.8 s | infrastructure as code, containerization, scripting | DevOps, cloud infrastructure |
| jd-06 | 8/8 | 7/8 | 2/3 | yes | yes | yes | 1 | 2.2 s |  |  |
| jd-07 | 11/11 | 11/11 | 0/0 | yes | yes | **no** | 1 | 3.3 s |  |  |
| jd-08 | 8/9 | 6/9 | 2/2 | yes | yes | yes | 1 | 2.7 s | stored procedures |  |
| jd-09 | 11/11 | 11/11 | 3/3 | yes | yes | yes | 1 | 2.9 s |  |  |
| jd-10 | 8/9 | 4/9 | 2/3 | yes | yes | yes | 1 | 2.4 s | workflow orchestration | cloud data warehouse |
| jd-11 | 10/10 | 6/10 | 3/3 | yes | yes | yes | 1 | 2.8 s |  |  |
| jd-12 | 5/10 | 3/10 | 1/1 | yes | yes | yes | 1 | 2.4 s | requirements gathering, user stories, process mapping, communication, data validation | Business Analyst, Banking |
| jd-13 | 7/8 | 7/8 | 2/4 | yes | yes | yes | 1 | 3.2 s | MITRE ATT&CK | security alert monitoring, security operations |
| jd-14 | 7/12 | 6/12 | 3/3 | yes | yes | yes | 1 | 3.2 s | ORM, Prisma, Sequelize, JWT, OAuth |  |
| jd-15 | 12/12 | 8/12 | 0/0 | yes | yes | yes | 1 | 2.8 s |  |  |
| jd-16 | 5/7 | 4/7 | 0/1 | yes | yes | yes | 1 | 2.2 s | technical writing, reading code | REST API design, data modeling, code reading |
| jd-17 | 6/7 | 6/7 | 3/3 | yes | yes | yes | 1 | 2.1 s | user flows | web design, mobile design |
| jd-18 | 10/10 | 5/10 | 2/2 | yes | yes | yes | 1 | 2.8 s |  |  |
| jd-19 | 9/10 | 9/10 | 3/3 | yes | yes | yes | 1 | 2.9 s | code reviews |  |
| jd-20 | 6/6 | 0/6 | 0/0 | yes | yes | yes | 1 | 1.6 s |  |  |
