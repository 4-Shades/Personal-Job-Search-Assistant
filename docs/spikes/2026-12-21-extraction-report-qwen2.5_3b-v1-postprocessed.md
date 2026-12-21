# Extraction spike report

| | |
|---|---|
| Run | 2026-12-21T19:06:42 |
| Model | `qwen2.5:3b` |
| Model digest | `357c53fb659c5076de1d65ccb0b397446227b71a42be9d1603d46168015c9e4b` |
| Prompt | v1 |
| Settings | temperature 0.0, seed 42, context 8192 |
| Sample | 20 descriptions from `/jobs/labeled` |

## Summary

| Measure | Model output | After post-processing | Target |
|---|---|---|---|
| **Required skill recall (SRS-76)** | **82.9%** | **82.9%** | 90.0% not met |
| Required recall in the right list | 60.4% | 67.9% | |
| Required items extracted only as preferred | 4 | 4 | |
| Required items matching no label | 15 of 170 | 15 of 170 | |
| Preferred recall | 81.4% | 81.4% | |
| Required qualification recall | 45.5% | 45.5% | |
| Minimum years correct | 9 of 20 | 20 of 20 | |
| Work arrangement correct | 20 of 20 | 20 of 20 | |
| Deadline correct | 20 of 20 | 20 of 20 | |
| Items dropped as not in the description | | 0 | |
| Items moved from skills to technologies | | 23 | |
| Valid on first attempt | 20 of 20 | | |
| Valid within 3 attempts | 20 of 20 | | |
| Time per extraction (first attempt) | mean 1.8 s, median 1.8 s, max 2.4 s | | 60.0 s met |
| Slowest job including retries | 2.4 s | | |
| Warm-up call (loads the model) | 9.5 s | | |

## Per description, after post-processing

| Job | Recall | Strict | Pref | Years | Arr. | Deadline | Time | Missed required | Extras | Dropped |
|---|---|---|---|---|---|---|---|---|---|---|
| jd-01 | 7/7 | 7/7 | 2/2 | yes | yes | yes | 1.8 s |  |  |  |
| jd-02 | 6/8 | 6/8 | 0/1 | yes | yes | yes | 1.9 s | presenting findings, Excel | present findings, analyze sales and customer data |  |
| jd-03 | 7/9 | 7/9 | 2/3 | yes | yes | yes | 2.4 s | test automation, API testing | automate regression tests, automate regression tests |  |
| jd-04 | 7/9 | 7/9 | 2/3 | yes | yes | yes | 1.3 s | responsive design, state management |  |  |
| jd-05 | 14/14 | 11/14 | 2/3 | yes | yes | yes | 2.2 s |  |  |  |
| jd-06 | 8/8 | 7/8 | 3/3 | yes | yes | yes | 1.9 s |  |  |  |
| jd-07 | 10/11 | 10/11 | 0/0 | yes | yes | yes | 1.8 s | networking |  |  |
| jd-08 | 7/9 | 7/9 | 2/2 | yes | yes | yes | 1.4 s | stored procedures, .NET |  |  |
| jd-09 | 7/11 | 7/11 | 3/3 | yes | yes | yes | 1.8 s | responsive design, deployment, cPanel, SSH |  |  |
| jd-10 | 7/9 | 7/9 | 2/3 | yes | yes | yes | 1.9 s | data modeling, workflow orchestration | cloud data warehouse |  |
| jd-11 | 6/10 | 5/10 | 2/3 | yes | yes | yes | 1.5 s | regression, classification, model evaluation, Jupyter |  |  |
| jd-12 | 8/10 | 5/10 | 1/1 | yes | yes | yes | 1.5 s | requirements gathering, user stories | gather and document requirements |  |
| jd-13 | 6/8 | 5/8 | 4/4 | yes | yes | yes | 2.1 s | incident response, log analysis | monitor security alerts, escalate security alerts, network fundamentals |  |
| jd-14 | 9/12 | 9/12 | 2/3 | yes | yes | yes | 2.4 s | authentication, automated testing, ORM | building web applications |  |
| jd-15 | 6/12 | 4/12 | 0/0 | yes | yes | yes | 2.1 s | routing and switching, OSPF, BGP, VLAN, PRTG, Zabbix | Design, Configure, Maintain |  |
| jd-16 | 7/7 | 4/7 | 0/1 | yes | yes | yes | 1.4 s |  |  |  |
| jd-17 | 7/7 | 6/7 | 3/3 | yes | yes | yes | 1.6 s |  | designing web and mobile products |  |
| jd-18 | 10/10 | 3/10 | 2/2 | yes | yes | yes | 1.7 s |  |  |  |
| jd-19 | 10/10 | 10/10 | 3/3 | yes | yes | yes | 2.3 s |  |  |  |
| jd-20 | 6/6 | 0/6 | 0/0 | yes | yes | yes | 1.2 s |  | Willing to learn new technologies |  |
