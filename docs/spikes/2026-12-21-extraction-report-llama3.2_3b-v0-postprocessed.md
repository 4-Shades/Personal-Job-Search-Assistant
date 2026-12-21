# Extraction spike report

| | |
|---|---|
| Run | 2026-12-21T20:48:36 |
| Model | `llama3.2:3b` |
| Model digest | `a80c4f17acd55265feec403c7aef86be0c25983ab279d83f3bcd3abbcb5b8b72` |
| Prompt | v0 |
| Settings | temperature 0.0, seed 42, context 8192 |
| Sample | 20 descriptions from `/jobs/labeled` |

## Summary

| Measure | Model output | After post-processing | Target |
|---|---|---|---|
| **Required skill recall (SRS-76)** | **86.6%** | **86.6%** | 90.0% not met |
| Required recall in the right list | 69.0% | 81.3% | |
| Required items extracted only as preferred | 1 | 1 | |
| Required items matching no label | 13 of 175 | 12 of 174 | |
| Preferred recall | 81.4% | 81.4% | |
| Required qualification recall | 90.9% | 90.9% | |
| Minimum years correct | 20 of 20 | 20 of 20 | |
| Work arrangement correct | 20 of 20 | 20 of 20 | |
| Deadline correct | 19 of 20 | 20 of 20 | |
| Items dropped as not in the description | | 17 | |
| Items moved from skills to technologies | | 40 | |
| Valid on first attempt | 20 of 20 | | |
| Valid within 3 attempts | 20 of 20 | | |
| Time per extraction (first attempt) | mean 1.9 s, median 1.9 s, max 2.5 s | | 60.0 s met |
| Slowest job including retries | 2.5 s | | |
| Warm-up call (loads the model) | 2.5 s | | |

## Per description, after post-processing

| Job | Recall | Strict | Pref | Years | Arr. | Deadline | Time | Missed required | Extras | Dropped |
|---|---|---|---|---|---|---|---|---|---|---|
| jd-01 | 6/7 | 6/7 | 2/2 | yes | yes | yes | 1.7 s | relational databases |  |  |
| jd-02 | 5/8 | 5/8 | 0/1 | yes | yes | yes | 1.8 s | data cleaning, presenting findings, pandas | Data analysis | preferredTechnologies: Docker, preferredTechnologies: Kubernetes, requiredQualifications: Bachelor's degree, preferredQualifications: Master's degree |
| jd-03 | 9/9 | 9/9 | 3/3 | yes | yes | yes | 1.9 s |  |  |  |
| jd-04 | 8/9 | 8/9 | 2/3 | yes | yes | yes | 1.7 s | Redux |  |  |
| jd-05 | 11/14 | 10/14 | 2/3 | yes | yes | yes | 2.5 s | infrastructure as code, containerization, scripting | DevOps, cloud infrastructure | requiredQualifications: Bachelor's degree, requiredQualifications: Master's degree |
| jd-06 | 8/8 | 7/8 | 2/3 | yes | yes | yes | 1.6 s |  |  |  |
| jd-07 | 11/11 | 11/11 | 0/0 | yes | yes | yes | 2.1 s |  |  |  |
| jd-08 | 8/9 | 7/9 | 2/2 | yes | yes | yes | 2.0 s | stored procedures |  | requiredQualifications: Bachelor's degree, requiredQualifications: Master's degree |
| jd-09 | 11/11 | 11/11 | 3/3 | yes | yes | yes | 2.1 s |  |  | requiredQualifications: Bachelor's degree, preferredQualifications: Master's degree |
| jd-10 | 8/9 | 8/9 | 2/3 | yes | yes | yes | 1.8 s | workflow orchestration | cloud data warehouse |  |
| jd-11 | 10/10 | 9/10 | 3/3 | yes | yes | yes | 2.0 s |  |  |  |
| jd-12 | 5/10 | 5/10 | 1/1 | yes | yes | yes | 1.7 s | requirements gathering, user stories, process mapping, communication, data validation | Business Analyst, Banking | requiredQualifications: Bachelor's degree |
| jd-13 | 7/8 | 6/8 | 2/4 | yes | yes | yes | 2.1 s | MITRE ATT&CK | security alert monitoring, security operations |  |
| jd-14 | 7/12 | 7/12 | 3/3 | yes | yes | yes | 2.3 s | ORM, Prisma, Sequelize, JWT, OAuth |  | requiredQualifications: Bachelor's degree in Computer Science or related field, preferredQualifications: Master's degree in Computer Science or related field |
| jd-15 | 12/12 | 10/12 | 0/0 | yes | yes | yes | 2.0 s |  |  |  |
| jd-16 | 5/7 | 4/7 | 0/1 | yes | yes | yes | 1.6 s | technical writing, reading code | REST API design, code reading | requiredSkills: data modeling |
| jd-17 | 6/7 | 6/7 | 3/3 | yes | yes | yes | 1.5 s | user flows | web design, mobile design |  |
| jd-18 | 10/10 | 8/10 | 2/2 | yes | yes | yes | 1.9 s |  |  |  |
| jd-19 | 9/10 | 9/10 | 3/3 | yes | yes | yes | 2.1 s | code reviews |  | requiredSkills: REST API design, requiredQualifications: Bachelor's degree, preferredQualifications: Master's degree |
| jd-20 | 6/6 | 6/6 | 0/0 | yes | yes | yes | 1.2 s |  |  |  |
