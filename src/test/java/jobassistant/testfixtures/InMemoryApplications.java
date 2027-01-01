package jobassistant.testfixtures;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import jobassistant.app.port.Applications;
import jobassistant.domain.application.Application;
import jobassistant.domain.application.ApplicationPackage;
import jobassistant.domain.application.PackageId;
import jobassistant.domain.job.JobId;

/** Applications in memory. */
public final class InMemoryApplications implements Applications {

    private final List<Application> applications = new ArrayList<>();

    @Override
    public synchronized void save(Application application) {
        for (int place = 0; place < applications.size(); place++) {
            if (applications.get(place).id().equals(application.id())) {
                applications.set(place, application);
                return;
            }
        }
        applications.addFirst(application);
    }

    @Override
    public synchronized Optional<Application> find(PackageId id) {
        return applications.stream().filter(application -> application.id().equals(id)).findFirst();
    }

    @Override
    public synchronized List<Application> findAll() {
        return List.copyOf(applications);
    }

    @Override
    public synchronized void moveAll(JobId from, JobId to) {
        applications.replaceAll(application -> {
            ApplicationPackage content = application.content();
            return content.job().equals(from) ? new Application(ApplicationPackage.restore(content.id(), to,
                    content.revision(), content.destination(), content.documents(), content.fields()),
                    application.preparedAt(), application.appliedAt()) : application;
        });
    }
}
