# Extraction spike report

| | |
|---|---|
| Run | 2026-12-21T20:47:49 |
| Model | `llama3.2:3b` |
| Model digest | `a80c4f17acd55265feec403c7aef86be0c25983ab279d83f3bcd3abbcb5b8b72` |
| Prompt | v2 |
| Settings | temperature 0.0, seed 42, context 8192 |
| Sample | 20 descriptions from `/jobs/labeled` |

## Summary

| Measure | Model output | After post-processing | Target |
|---|---|---|---|
| **Required skill recall (SRS-76)** | **88.8%** | **88.8%** | 90.0% not met |
| Required recall in the right list | 71.1% | 84.0% | |
| Required items extracted only as preferred | 0 | 0 | |
| Required items matching no label | 14 of 180 | 13 of 179 | |
| Preferred recall | 86.0% | 86.0% | |
| Required qualification recall | 90.9% | 90.9% | |
| Minimum years correct | 20 of 20 | 20 of 20 | |
| Work arrangement correct | 19 of 20 | 19 of 20 | |
| Deadline correct | 17 of 20 | 20 of 20 | |
| Items dropped as not in the description | | 7 | |
| Items moved from skills to technologies | | 41 | |
| Valid on first attempt | 20 of 20 | | |
| Valid within 3 attempts | 20 of 20 | | |
| Time per extraction (first attempt) | mean 1.8 s, median 1.8 s, max 2.5 s | | 60.0 s met |
| Slowest job including retries | 2.5 s | | |
| Warm-up call (loads the model) | 16.4 s | | |

## Per description, after post-processing

| Job | Recall | Strict | Pref | Years | Arr. | Deadline | Time | Missed required | Extras | Dropped |
|---|---|---|---|---|---|---|---|---|---|---|
| jd-01 | 6/7 | 6/7 | 2/2 | yes | yes | yes | 1.9 s | relational databases |  |  |
| jd-02 | 7/8 | 7/8 | 1/1 | yes | yes | yes | 2.1 s | data cleaning | data analysis | requiredQualifications: Bachelor's degree in Computer Science or related field, preferredQualifications: Master's degree in Computer Science or related field |
| jd-03 | 9/9 | 9/9 | 2/3 | yes | yes | yes | 1.8 s |  |  |  |
| jd-04 | 8/9 | 8/9 | 2/3 | yes | **no** | yes | 1.7 s | Redux |  |  |
| jd-05 | 14/14 | 11/14 | 2/3 | yes | yes | yes | 2.5 s |  | cloud infrastructure management, EC2, S3, IAM, VPC |  |
| jd-06 | 8/8 | 7/8 | 2/3 | yes | yes | yes | 1.6 s |  |  |  |
| jd-07 | 8/11 | 7/11 | 0/0 | yes | yes | yes | 1.8 s | TCP/IP, DNS, DHCP |  |  |
| jd-08 | 7/9 | 6/9 | 2/2 | yes | yes | yes | 1.8 s | stored procedures, .NET |  | requiredQualifications: Bachelor's degree in Computer Science or related field, preferredQualifications: Master's degree in Computer Science or related field |
| jd-09 | 10/11 | 9/11 | 3/3 | yes | yes | yes | 1.9 s | deployment |  |  |
| jd-10 | 8/9 | 8/9 | 2/3 | yes | yes | yes | 1.9 s | workflow orchestration |  |  |
| jd-11 | 9/10 | 9/10 | 3/3 | yes | yes | yes | 1.8 s | Jupyter |  |  |
| jd-12 | 8/10 | 8/10 | 1/1 | yes | yes | yes | 1.7 s | requirements gathering, user stories | Business Analyst | requiredQualifications: Bachelor's degree in Business Administration or related field |
| jd-13 | 7/8 | 7/8 | 4/4 | yes | yes | yes | 2.2 s | MITRE ATT&CK | security operations |  |
| jd-14 | 8/12 | 8/12 | 3/3 | yes | yes | yes | 2.0 s | Prisma, Sequelize, JWT, OAuth | building web applications |  |
| jd-15 | 11/12 | 10/12 | 0/0 | yes | yes | yes | 1.8 s | firewalls | configuration | requiredSkills: maintenance |
| jd-16 | 6/7 | 5/7 | 1/1 | yes | yes | yes | 1.4 s | Git |  |  |
| jd-17 | 7/7 | 7/7 | 3/3 | yes | yes | yes | 1.6 s |  | web design, mobile design |  |
| jd-18 | 9/10 | 9/10 | 2/2 | yes | yes | yes | 2.0 s | SFDX |  |  |
| jd-19 | 10/10 | 10/10 | 2/3 | yes | yes | yes | 2.1 s |  | high-throughput services | preferredQualifications: None |
| jd-20 | 6/6 | 6/6 | 0/0 | yes | yes | yes | 1.2 s |  |  |  |
